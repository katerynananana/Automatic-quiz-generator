package com.quizzlet.demo.services.quizzlet.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.quizzlet.demo.services.quizzlet.QuizzletService;
import com.quizzlet.demo.services.quizzlet.model.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.MultipartBodyBuilder;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;


import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@RequiredArgsConstructor
@Service
public class QuizzletServiceImpl implements QuizzletService {

    private final WebClient webClient;
    private final ObjectMapper objectMapper;

    @Value("${openai.api.uri}")
    private String apiUrl;

    @Value("${openai.api.token}")
    private String token;

    @Value("${openai.api.assistants.quizzlet}")
    private String quizzletAssistantId;

    public Mono<OpenAiThread> createThread() {
        Mono<String> vsIdMono = webClient.post()
                .uri(apiUrl + "/v1/vector_stores")
                .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("name", "thread-store"))
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
                .map(m -> (String) m.get("id"));

        return vsIdMono.flatMap(vsId ->
                webClient.post()
                        .uri(apiUrl + "/v1/threads")
                        .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                        .contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(Map.of(
                                "tool_resources", Map.of(
                                        "file_search", Map.of("vector_store_ids", List.of(vsId))
                                )
                        ))
                        .retrieve()
                        .bodyToMono(OpenAiThread.class)
        );
    }


    @Override
    public Mono<ThreadDeleteResponse> closeThread(String threadId) {
        String threadUrl = apiUrl + "/v1/threads/" + threadId;

        Mono<List<String>> vsIdsMono = webClient.get()
                .uri(threadUrl)
                .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
                .map(thread -> {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> toolResources =
                            (Map<String, Object>) thread.getOrDefault("tool_resources", Map.of());
                    @SuppressWarnings("unchecked")
                    Map<String, Object> fileSearch =
                            (Map<String, Object>) toolResources.getOrDefault("file_search", Map.of());
                    @SuppressWarnings("unchecked")
                    List<String> vsIds =
                            (List<String>) fileSearch.getOrDefault("vector_store_ids", List.of());
                    return vsIds;
                })
                .onErrorReturn(List.of());


        Function<String, Mono<List<String>>> listStoreFileIds = (vsId) -> {
            String base = apiUrl + "/v1/vector_stores/" + vsId + "/files";

            Mono<List<String>> seed = Mono.just(new ArrayList<String>());
            return seed.expand(list -> {

                        String after = (list instanceof PaginatedCollector pc) ? pc.after : null;
                        String uri = after == null ? base : base + "?after=" + after;

                        return webClient.get()
                                .uri(uri)
                                .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                                .retrieve()
                                .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
                                .map(resp -> {
                                    @SuppressWarnings("unchecked")
                                    List<Map<String, Object>> data = (List<Map<String, Object>>) resp.getOrDefault("data", List.of());
                                    @SuppressWarnings("unchecked")
                                    Map<String, Object> last = data.isEmpty() ? null : data.get(data.size() - 1);
                                    String nextAfter = null;
                                    if (last != null) {

                                        Object lid = last.get("id");
                                        nextAfter = lid == null ? null : lid.toString();
                                    }

                                    List<String> ids = new ArrayList<>();
                                    for (Map<String, Object> it : data) {
                                        Object id = it.get("id");
                                        if (id != null) ids.add(id.toString());
                                    }


                                    return (List<String>) new PaginatedCollector(ids, nextAfter);
                                })
                                .onErrorResume(e -> Mono.empty());
                    })
                    .takeUntil(list -> !(list instanceof PaginatedCollector pc) || pc.after == null)
                    .reduce(new ArrayList<String>(), (acc, part) -> {
                        if (part instanceof PaginatedCollector pc) acc.addAll(pc.items);
                        return acc;
                    });
        };

        Function<String, Mono<Void>> purgeAndDeleteStore = (vsId) ->
                listStoreFileIds.apply(vsId)
                        .flatMapMany(Flux::fromIterable)
                        .flatMap(fileId ->

                                webClient.delete()
                                        .uri(apiUrl + "/v1/vector_stores/{vsId}/files/{fileId}", vsId, fileId)
                                        .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                                        .retrieve()
                                        .toBodilessEntity()
                                        .then()
                                        .onErrorResume(e -> Mono.<Void>empty())

                                        .then(
                                                webClient.delete()
                                                        .uri(apiUrl + "/v1/files/{fileId}", fileId)
                                                        .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                                                        .retrieve()
                                                        .toBodilessEntity()
                                                        .then()
                                                        .onErrorResume(e -> Mono.<Void>empty())
                                        )
                        )
                        .then(

                                webClient.delete()
                                        .uri(apiUrl + "/v1/vector_stores/{id}", vsId)
                                        .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                                        .retrieve()
                                        .toBodilessEntity()
                                        .then()
                                        .onErrorResume(e -> Mono.<Void>empty())
                        );

        Mono<Void> purgeAllStores = vsIdsMono
                .flatMapMany(Flux::fromIterable)
                .flatMap(purgeAndDeleteStore)
                .then();

        Mono<ThreadDeleteResponse> deleteThread = webClient.delete()
                .uri(threadUrl)
                .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .bodyToMono(ThreadDeleteResponse.class);

        return purgeAllStores
                .then(deleteThread)
                .doOnError(err -> {
                    if (err instanceof WebClientResponseException wcre) {
                        log.error(wcre.getResponseBodyAsString());
                    }
                    log.error(err.getMessage());
                });
    }


    private static final class PaginatedCollector extends ArrayList<String> {
        final List<String> items;
        final String after;
        PaginatedCollector(List<String> items, String after) {
            this.items = items;
            this.after = after;
        }
    }


    public Mono<OpenAiThread> addFilesToThread(String threadId, Flux<FilePart> files) {
        Flux<FilePart> safeFiles = (files == null ? Flux.<FilePart>empty() : files);


        Mono<List<String>> fileIdsMono = safeFiles
                .flatMap(fp -> uploadFile(fp, "assistants", fp.filename(), 3600L))
                .map(OpenAiFile::getId)
                .collectList();


        Mono<String> firstVsIdMono = webClient.get()
                .uri(apiUrl + "/v1/threads/{tid}", threadId)
                .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
                .map(threadObj -> {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> toolResources =
                            (Map<String, Object>) threadObj.getOrDefault("tool_resources", Map.of());
                    @SuppressWarnings("unchecked")
                    Map<String, Object> fileSearch =
                            (Map<String, Object>) toolResources.getOrDefault("file_search", Map.of());
                    @SuppressWarnings("unchecked")
                    List<String> vsIds =
                            (List<String>) fileSearch.getOrDefault("vector_store_ids", List.of());
                    if (vsIds.isEmpty()) {
                        throw new IllegalStateException("Thread has no vector_store_ids. It should be created with one.");
                    }
                    return vsIds.get(0);
                });


        return Mono.zip(fileIdsMono, firstVsIdMono)
                .flatMap(tuple -> {
                    List<String> fileIds = tuple.getT1();
                    String vsId = tuple.getT2();

                    if (fileIds == null || fileIds.isEmpty()) {

                        return webClient.get()
                                .uri(apiUrl + "/v1/threads/{tid}", threadId)
                                .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                                .retrieve()
                                .bodyToMono(OpenAiThread.class);
                    }

                    return Flux.fromIterable(fileIds)
                            .flatMap(fid -> webClient.post()
                                    .uri(apiUrl + "/v1/vector_stores/{vsId}/files", vsId)
                                    .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .bodyValue(Map.of("file_id", fid))
                                    .retrieve()
                                    .toBodilessEntity()
                                    .then()
                                    .onErrorResume(e -> Mono.<Void>empty()))
                            .then(
                                    webClient.get()
                                            .uri(apiUrl + "/v1/threads/{tid}", threadId)
                                            .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                                            .retrieve()
                                            .bodyToMono(OpenAiThread.class)
                            );
                });
    }



    @Override
    public Workspace getWorkspaceByAssistantThreadId(String threadId) {
        return null;
    }

    @Override
    public QuizzletAssistantResponse sendQuizRequest(QuizzletAssistantRequestSettings settings, String threadId) {
        String url = "/v1/threads/" + threadId + "/messages";

        var thread = webClient.post()
                .uri(apiUrl + url)
                .headers(h -> h.setBearerAuth(token))
                .header("OpenAI-Beta", "assistants=v2")
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .bodyToMono(QuizzletAssistantResponse.class)
                .block();

        return null;
    }

    @Override
    public Mono<OpenAiFile> uploadFile(MultipartFile file, String purpose, String fileName, Long expiresInSec) {
        final String url = apiUrl + "/v1/files";

        final String effectiveName =
                (fileName != null && !fileName.isBlank())
                        ? fileName
                        : (file.getOriginalFilename() != null ? file.getOriginalFilename() : "upload.bin");


        MultipartBodyBuilder mb = new MultipartBodyBuilder();
        mb.part("purpose", purpose).contentType(MediaType.TEXT_PLAIN);
        mb.part("file", file.getResource())
                .filename(effectiveName)
                .contentType(file.getContentType() != null
                        ? MediaType.parseMediaType(file.getContentType())
                        : MediaType.APPLICATION_OCTET_STREAM);

        if (expiresInSec != null) {
            mb.part("expires_after[anchor]", "created_at").contentType(MediaType.TEXT_PLAIN);
            mb.part("expires_after[seconds]", String.valueOf(expiresInSec)).contentType(MediaType.TEXT_PLAIN);
        }

        return webClient.post()
                .uri(url)
                .headers(h -> h.setBearerAuth(token))
                .header("OpenAI-Beta", "assistants=v2")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(BodyInserters.fromMultipartData(mb.build()))
                .retrieve()
                .bodyToMono(OpenAiFile.class);
    }

    public Mono<OpenAiFile> uploadFile(FilePart filePart, String purpose, String fileName, Long expiresInSec) {
        final String url = apiUrl + "/v1/files";
        final String effectiveName =
                (fileName != null && !fileName.isBlank()) ? fileName :
                        (filePart.filename() != null ? filePart.filename() : "upload.bin");

        MultipartBodyBuilder mb = new MultipartBodyBuilder();
        mb.part("purpose", purpose).contentType(MediaType.TEXT_PLAIN);

        mb.part("file", filePart)
                .filename(effectiveName)
                .contentType(MediaType.APPLICATION_OCTET_STREAM);

        if (expiresInSec != null) {
            mb.part("expires_after[anchor]", "created_at").contentType(MediaType.TEXT_PLAIN);
            mb.part("expires_after[seconds]", String.valueOf(expiresInSec)).contentType(MediaType.TEXT_PLAIN);
        }

        return webClient.post()
                .uri(url)
                .headers(h -> h.setBearerAuth(token))
                .header("OpenAI-Beta", "assistants=v2")
                .contentType(MediaType.MULTIPART_FORM_DATA)
                .body(BodyInserters.fromMultipartData(mb.build()))
                .retrieve()
                .bodyToMono(OpenAiFile.class)
                .doOnError(err -> {
                    if (err instanceof WebClientResponseException wcre) log.error(wcre.getResponseBodyAsString());
                    log.error("uploadFile(FilePart) error: {}", err.getMessage());
                });
    }

    @Override
    public OpenAiFile uploadFileFromWorkspace(MultipartFile file, String purpose, String fileName, String expiresInSec, String threadId) {
        return null;
    }

    @Override
    public Flux<ServerSentEvent<Object>> singleQuizRequest(QuizzletAssistantRequestSettings settings,
                                                           Flux<FilePart> files) {
        Mono<OpenAiThread> threadMono = createThread();


        Mono<List<String>> fileIdsMono = (files == null ? Flux.<FilePart>empty() : files)
                .flatMap(fp -> uploadFile(fp, "assistants", fp.filename(), 3600L))
                .map(OpenAiFile::getId)
                .collectList();

        return threadMono.flatMapMany(thread -> {
            final String threadId = thread.getId();

            return fileIdsMono.flatMapMany(fileIds -> {
                Mono<Void> prepareVector =
                        getFirstThreadVectorStoreId(threadId)
                                .flatMap(vsId -> addFilesToVectorStore(vsId, fileIds));


                String content;
                try
                {
                    content = objectMapper.writeValueAsString(settings);
                }
                catch (Exception e) {
                    throw new RuntimeException("Failed to serialize settings to JSON", e);
                }


                Mono<Void> addMessage = prepareVector.then(
                        webClient.post()
                                .uri(apiUrl + "/v1/threads/{tid}/messages", threadId)
                                .headers(h -> h.setBearerAuth(token))
                                .header("OpenAI-Beta", "assistants=v2")
                                .contentType(MediaType.APPLICATION_JSON)
                                .bodyValue(Map.of("role", "user", "content", content))
                                .retrieve()
                                .bodyToMono(Void.class)
                );

                Flux<ServerSentEvent<Object>> sse = addMessage.thenMany(
                        webClient.post()
                                .uri(apiUrl + "/v1/threads/{tid}/runs", threadId)
                                .headers(h -> h.setBearerAuth(token))
                                .header("OpenAI-Beta", "assistants=v2")
                                .contentType(MediaType.APPLICATION_JSON)
                                .accept(MediaType.TEXT_EVENT_STREAM)
                                .bodyValue(Map.of("assistant_id", quizzletAssistantId, "stream", true))
                                .exchangeToFlux(resp ->
                                        resp.bodyToFlux(org.springframework.core.io.buffer.DataBuffer.class)
                                                .map(db -> {
                                                    byte[] bytes = new byte[db.readableByteCount()];
                                                    db.read(bytes);
                                                    return new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
                                                })
                                )
                                .transform(this::decodeSse)
                                .map(frame -> {
                                    Object payload;
                                    try { payload = objectMapper.readTree(frame.data); }
                                    catch (Exception ignore) { payload = Map.of("raw", frame.data); }
                                    return ServerSentEvent.builder()
                                            .event(frame.event == null || frame.event.isBlank() ? "data" : frame.event)
                                            .data(payload)
                                            .build();
                                })
                                .takeUntil(evt -> hasType(evt, "thread.run.completed") || hasType(evt, "response.completed"))
                                .concatWith(fetchFinalMessageAsEvent(threadId))
                                .doFinally(sig -> closeThread(threadId).subscribe())
                );


                return sse;
            });
        });
    }

    private Mono<String> getFirstThreadVectorStoreId(String threadId) {
        return webClient.get()
                .uri(apiUrl + "/v1/threads/{tid}", threadId)
                .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
                .map(threadObj -> {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> tr = (Map<String, Object>) threadObj.getOrDefault("tool_resources", Map.of());
                    @SuppressWarnings("unchecked")
                    Map<String, Object> fs = (Map<String, Object>) tr.getOrDefault("file_search", Map.of());
                    @SuppressWarnings("unchecked")
                    List<String> vsIds = (List<String>) fs.getOrDefault("vector_store_ids", List.of());
                    if (vsIds.isEmpty()) throw new IllegalStateException("Thread has no vector_store_ids");
                    return vsIds.get(0);
                });
    }




    private Mono<Void> addFilesToVectorStore(String vectorStoreId, List<String> fileIds) {
        if (fileIds == null || fileIds.isEmpty()) return Mono.empty();

        return Flux.fromIterable(fileIds)
                .flatMap(fid -> webClient.post()
                        .uri(apiUrl + "/v1/vector_stores/{vsId}/files", vectorStoreId)
                        .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                        .contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(Map.of("file_id", fid))
                        .retrieve()
                        .toBodilessEntity()
                        .then()
                        .onErrorResume(e -> Mono.<Void>empty())
                )
                .then();
    }

    private ServerSentEvent<Object> toSseEvent(String json) {
        try {
            JsonNode node = objectMapper.readTree(json);
            String type = node.path("type").asText("");
            return ServerSentEvent.<Object>builder()
                    .event(type.isEmpty() ? "data" : type)
                    .data(node)
                    .build();
        } catch (Exception e) {
            return ServerSentEvent.<Object>builder()
                    .event("error")
                    .data(Map.of("parse_error", e.getMessage(), "raw", json))
                    .build();
        }
    }

    private boolean hasType(ServerSentEvent<?> evt, String type) {
        return type.equals(evt.event());
    }


    private Flux<ServerSentEvent<Object>> fetchFinalMessageAsEvent(String threadId) {
        return webClient.get()

                .uri(apiUrl + "/v1/threads/{tid}/messages?order=desc&limit=1&role=assistant", threadId)
                .headers(h -> h.setBearerAuth(token))
                .header("OpenAI-Beta", "assistants=v2")
                .retrieve()
                .bodyToMono(String.class)
                .map(json -> {
                    try {
                        JsonNode root = objectMapper.readTree(json);
                        JsonNode data = root.path("data");
                        if (!data.isArray() || data.size() == 0) {
                            return Map.of("error", "no_assistant_message", "raw", json);
                        }

                        JsonNode msg = data.get(0);
                        JsonNode content = msg.path("content");
                        if (!content.isArray() || content.size() == 0) {
                            return Map.of("error", "no_content", "raw", json);
                        }


                        JsonNode textBlock = null;
                        for (JsonNode part : content) {
                            if ("text".equals(part.path("type").asText())) {
                                textBlock = part.path("text");
                                break;
                            }
                        }
                        if (textBlock == null || textBlock.isMissingNode()) {
                            return Map.of("error", "no_text_block", "raw", json);
                        }

                        String value = textBlock.path("value").asText(null);
                        if (value == null) {
                            return Map.of("error", "no_text_value", "raw", json);
                        }


                        try {
                            return objectMapper.readTree(value);
                        } catch (Exception ignored) {
                            return Map.of("value", value);
                        }
                    } catch (Exception e) {
                        return Map.of("parse_error", e.getMessage(), "raw", json);
                    }
                })
                .map(payload -> ServerSentEvent.<Object>builder()
                        .event("final")
                        .data(payload)
                        .build())
                .flux();
    }


    private static class SseFrame {
        final String event; final String data;
        SseFrame(String event, String data) { this.event = event; this.data = data; }
    }

    private Flux<SseFrame> decodeSse(Flux<String> raw) {
        return raw
                .flatMap(chunk -> Flux.fromArray(chunk.split("\\r?\\n")))
                .map(String::trim)
                .windowUntil(String::isEmpty)
                .flatMap(window -> window
                        .filter(l -> !l.isEmpty())
                        .collectList()
                        .map(lines -> {
                            String event = "message";
                            StringBuilder data = new StringBuilder();
                            for (String l : lines) {
                                if (l.startsWith("event:")) {
                                    event = l.substring(6).trim();
                                } else if (l.startsWith("data:")) {
                                    if (data.length() > 0) data.append('\n');
                                    data.append(l.substring(5).trim());
                                }
                            }
                            return new SseFrame(event, data.toString());
                        })
                )
                .filter(f -> f.data != null && !f.data.isBlank())
                .filter(f -> !"[DONE]".equals(f.data));
    }

    @Override
    public Mono<VectorStore> createVectorStoreWithFiles(String name, Flux<FilePart> files) {
        Flux<FilePart> safe = files == null ? Flux.empty() : files;
        long thirtyDaysSec = Duration.ofDays(30).toSeconds();

        Mono<java.util.List<String>> fileIdsMono = safe
                .flatMap(fp -> uploadFile(fp, "assistants", fp.filename(), thirtyDaysSec))
                .map(OpenAiFile::getId)
                .collectList();

        return fileIdsMono.flatMap(fileIds ->
                webClient.post()
                        .uri(apiUrl + "/v1/vector_stores")
                        .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                        .contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(Map.of(
                                "name", name != null ? name : "vs-" + System.currentTimeMillis(),
                                "file_ids", fileIds,
                                "expires_after", Map.of(
                                        "anchor", "last_active_at",
                                        "days", 30
                                )
                        ))
                        .retrieve()
                        .bodyToMono(VectorStore.class)
        );
    }

    @Override
    public Mono<Void> deleteVectorStore(String vectorStoreId) {
        return purgeVectorStore(vectorStoreId)
                .then(webClient.delete()
                        .uri(apiUrl + "/v1/vector_stores/{id}", vectorStoreId)
                        .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                        .retrieve()
                        .toBodilessEntity()
                        .then()
                        .doOnError(e -> {
                            if (e instanceof WebClientResponseException wcre) {
                                log.error("listVectorStores error status={} body={}",
                                        wcre.getStatusCode(), wcre.getResponseBodyAsString());
                            } else {
                                log.error("listVectorStores error: {}", e.getMessage(), e);
                            }
                        })
                        .onErrorResume(e -> {
                            log.error("deleteVectorStore error: {}", e.getMessage());
                            return Mono.empty();
                        }));
    }

    @Override
    public Mono<VectorStoreList> listVectorStores() {
        String url = apiUrl + "/v1/vector_stores";
        return webClient.get()
                .uri(url)
                .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                .retrieve()
                .bodyToMono(VectorStoreList.class)
                .doOnError(e -> {
                    if (e instanceof WebClientResponseException wcre) {
                        log.error("listVectorStores error status={} body={}",
                                wcre.getStatusCode(), wcre.getResponseBodyAsString());
                    } else {
                        log.error("listVectorStores error: {}", e.getMessage(), e);
                    }
                });
    }

    @Override
    public Flux<ServerSentEvent<Object>> quizRequestOnVectorStore(QuizzletAssistantRequestSettings settings,
                                                                  String vectorStoreId) {

        Mono<OpenAiThread> threadMono = webClient.post()
                .uri(apiUrl + "/v1/threads")
                .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of("tool_resources",
                        Map.of("file_search", Map.of("vector_store_ids", java.util.List.of(vectorStoreId)))))
                .retrieve()
                .bodyToMono(OpenAiThread.class);


        String content;
        try
        {
            content = objectMapper.writeValueAsString(settings);
        }
        catch (Exception e) {
            throw new RuntimeException("Failed to serialize settings to JSON", e);
        }

        return threadMono.flatMapMany(thread -> {
            String threadId = thread.getId();
            Mono<Void> addMessage = webClient.post()
                    .uri(apiUrl + "/v1/threads/{tid}/messages", threadId)
                    .headers(h -> h.setBearerAuth(token))
                    .header("OpenAI-Beta", "assistants=v2")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(Map.of("role", "user", "content", content))
                    .retrieve()
                    .bodyToMono(Void.class);

            Flux<ServerSentEvent<Object>> stream = addMessage.thenMany(
                    webClient.post()
                            .uri(apiUrl + "/v1/threads/{tid}/runs", threadId)
                            .headers(h -> h.setBearerAuth(token))
                            .header("OpenAI-Beta", "assistants=v2")
                            .contentType(MediaType.APPLICATION_JSON)
                            .accept(MediaType.TEXT_EVENT_STREAM)
                            .bodyValue(Map.of("assistant_id", quizzletAssistantId, "stream", true))
                            .exchangeToFlux(resp ->
                                    resp.bodyToFlux(org.springframework.core.io.buffer.DataBuffer.class)
                                            .map(db -> {
                                                byte[] b = new byte[db.readableByteCount()];
                                                db.read(b);
                                                return new String(b, java.nio.charset.StandardCharsets.UTF_8);
                                            })
                            )
                            .transform(this::decodeSse)
                            .map(frame -> {
                                Object payload;
                                try { payload = objectMapper.readTree(frame.data); }
                                catch (Exception ignore) { payload = Map.of("raw", frame.data); }
                                return ServerSentEvent.builder()
                                        .event(frame.event == null || frame.event.isBlank() ? "data" : frame.event)
                                        .data(payload)
                                        .build();
                            })
                            .takeUntil(evt -> hasType(evt, "thread.run.completed") || hasType(evt, "response.completed"))
                            .concatWith(fetchFinalMessageAsEvent(threadId))
                            .doFinally(sig -> closeThread(threadId).subscribe())
            );
            return stream;
        });
    }



    private Mono<java.util.List<String>> listVectorStoreFileIds(String vsId) {
        String url = apiUrl + "/v1/vector_stores/" + vsId + "/files";

        return webClient.get()
                .uri(url)
                .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                .retrieve()
                .bodyToMono(VectorStoreFilesList.class)
                .map(resp -> {
                    if (resp.getData() == null) {
                        return java.util.List.<String>of();
                    }
                    return resp.getData().stream()
                            .map(VectorStoreFilesList.Item::getId)
                            .toList();
                })
                .doOnError(e -> {
                    if (e instanceof org.springframework.web.reactive.function.client.WebClientResponseException wcre) {
                        log.error("listVectorStoreFileIds error status={} body={}",
                                wcre.getStatusCode(), wcre.getResponseBodyAsString());
                    } else {
                        log.error("listVectorStoreFileIds error: {}", e.getMessage(), e);
                    }
                })
                .onErrorReturn(java.util.List.of());
    }

    private Mono<Void> purgeVectorStore(String vsId) {
        return listVectorStoreFileIds(vsId)
                .flatMapMany(Flux::fromIterable)
                .flatMap(fileId ->
                        webClient.delete()
                                .uri(apiUrl + "/v1/vector_stores/{vsId}/files/{fid}", vsId, fileId)
                                .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                                .retrieve()
                                .toBodilessEntity()
                                .then()
                                .onErrorResume(e -> Mono.empty())
                                .then(webClient.delete()
                                        .uri(apiUrl + "/v1/files/{fid}", fileId)
                                        .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                                        .retrieve()
                                        .toBodilessEntity()
                                        .then()
                                        .onErrorResume(e -> Mono.empty())
                                )
                )
                .then();
    }


    private static final class PaginatedVectorStores extends java.util.ArrayList<VectorStore> {
        final java.util.List<VectorStore> items; final String after;
        PaginatedVectorStores(java.util.List<VectorStore> items, String after) { this.items = items; this.after = after; }
    }

    @Override
    public Mono<List<OpenAiFile>> listFiles() {
        final String url = apiUrl + "/v1/files";
        return webClient.get()
                .uri(url)
                .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {})
                .map(resp -> {
                    @SuppressWarnings("unchecked")
                    List<Map<String, Object>> data = (List<Map<String, Object>>) resp.getOrDefault("data", List.of());
                    return data.stream()
                            .map(m -> objectMapper.convertValue(m, OpenAiFile.class))
                            .collect(Collectors.toList());
                })
                .doOnError(e -> {
                    if (e instanceof WebClientResponseException wcre) {
                        log.error("listFiles error status={} body={}", wcre.getStatusCode(), wcre.getResponseBodyAsString());
                    } else {
                        log.error("listFiles error: {}", e.getMessage(), e);
                    }
                });
    }

    @Override
    public Mono<Void> deleteFile(String fileId) {
        final String url = apiUrl + "/v1/files/{id}";
        return webClient.delete()
                .uri(url, fileId)
                .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                .retrieve()
                .toBodilessEntity()
                .then()
                .doOnError(e -> {
                    if (e instanceof WebClientResponseException wcre) {
                        log.error("deleteFile error status={} body={}", wcre.getStatusCode(), wcre.getResponseBodyAsString());
                    } else {
                        log.error("deleteFile error: {}", e.getMessage(), e);
                    }
                });
    }

    @Override
    public Mono<List<OpenAiFile>> uploadFiles(Flux<FilePart> files, String purpose, Long expiresInSec) {
        Flux<FilePart> safe = files == null ? Flux.empty() : files;
        return safe
                .flatMap(fp -> uploadFile(fp, purpose != null ? purpose : "assistants", fp.filename(), expiresInSec))
                .collectList();
    }

    @Override
    public Flux<ServerSentEvent<Object>> quizRequestOnFiles(GenerateOnFilesRequest request) {
        QuizzletAssistantRequestSettings settings = request.getSettings();
        List<String> fileIds = request.getFileIds();


        Map<String, Object> toolResources = (fileIds == null || fileIds.isEmpty())
                ? Map.of()
                : Map.of("tool_resources", Map.of(
                        "code_interpreter", Map.of("file_ids", fileIds)
                ));

        Mono<OpenAiThread> threadMono = webClient.post()
                .uri(apiUrl + "/v1/threads")
                .headers(h -> { h.setBearerAuth(token); h.add("OpenAI-Beta", "assistants=v2"); })
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(toolResources.isEmpty() ? Map.of() : toolResources)
                .retrieve()
                .bodyToMono(OpenAiThread.class);


                List<Map<String, Object>> contentParts = new ArrayList<>();

                try {

                    String settingsJson = objectMapper.writeValueAsString(request.getSettings());
                    contentParts.add(Map.of(
                            "type", "text",
                            "text", settingsJson
                    ));
                } catch (Exception e) {
                    throw new RuntimeException("Failed to serialize settings to JSON", e);
                }


                List<String> fileIds_vision = request.getFileIds_Vision();
                if (fileIds_vision != null && !fileIds_vision.isEmpty()) {
                    for (String fileId : fileIds_vision) {
                        contentParts.add(Map.of(
                                "type", "image_file",
                                "image_file", Map.of("file_id", fileId)
                        ));
                    }
                }


        return threadMono.flatMapMany(thread -> {
            String threadId = thread.getId();

            Mono<Void> addMessage = webClient.post()
                    .uri(apiUrl + "/v1/threads/{tid}/messages", threadId)
                    .headers(h -> h.setBearerAuth(token))
                    .header("OpenAI-Beta", "assistants=v2")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(Map.of("role", "user", "content", contentParts))
                    .retrieve()
                    .bodyToMono(Void.class);

            return addMessage.thenMany(
                    webClient.post()
                            .uri(apiUrl + "/v1/threads/{tid}/runs", threadId)
                            .headers(h -> h.setBearerAuth(token))
                            .header("OpenAI-Beta", "assistants=v2")
                            .contentType(MediaType.APPLICATION_JSON)
                            .accept(MediaType.TEXT_EVENT_STREAM)
                            .bodyValue(Map.of("assistant_id", quizzletAssistantId, "stream", true))
                            .exchangeToFlux(resp ->
                                    resp.bodyToFlux(org.springframework.core.io.buffer.DataBuffer.class)
                                            .map(db -> {
                                                byte[] b = new byte[db.readableByteCount()];
                                                db.read(b);
                                                return new String(b, java.nio.charset.StandardCharsets.UTF_8);
                                            })
                            )
                            .transform(this::decodeSse)
                            .map(frame -> {
                                Object payload;
                                try { payload = objectMapper.readTree(frame.data); }
                                catch (Exception ignore) { payload = Map.of("raw", frame.data); }
                                return ServerSentEvent.builder()
                                        .event(frame.event == null || frame.event.isBlank() ? "data" : frame.event)
                                        .data(payload)
                                        .build();
                            })
                            .takeUntil(evt -> hasType(evt, "thread.run.completed") || hasType(evt, "response.completed"))
                            .concatWith(fetchFinalMessageAsEvent(threadId))
                            .doFinally(sig -> closeThread(threadId).subscribe())
            );
        });
    }
}
