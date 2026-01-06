package com.quizzlet.demo.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.quizzlet.demo.services.quizzlet.QuizzletService;
import com.quizzlet.demo.services.quizzlet.model.QuizzletAssistantRequestSettings;
import com.quizzlet.demo.services.quizzlet.model.VectorStore;
import com.quizzlet.demo.services.quizzlet.model.VectorStoreList;
import com.quizzlet.demo.services.quizzlet.model.OpenAiFile;
import com.quizzlet.demo.services.quizzlet.model.GenerateOnFilesRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;


@RestController
@RequestMapping("/quizzlet")
@Slf4j
@RequiredArgsConstructor
public class QuizzletController {

    private final QuizzletService quizzletService;
    private final ObjectMapper objectMapper;

    @PostMapping(
            path = "/generate",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.TEXT_EVENT_STREAM_VALUE
    )
    public Flux<ServerSentEvent<Object>> generate(
            @RequestPart("settings") QuizzletAssistantRequestSettings settings,
            @RequestPart(value = "files", required = false) Flux<FilePart> files
    ) {
        return quizzletService.singleQuizRequest(settings, files);
    }

    @PostMapping(
            path = "/vector-store",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public Mono<VectorStore> createVectorStore(
            @RequestPart(value = "name", required = false) String name,
            @RequestPart(value = "files", required = false) Flux<FilePart> files
    ) {
        return quizzletService.createVectorStoreWithFiles(name, files);
    }

    @DeleteMapping(path = "/vector-store/{id}")
    public Mono<Void> deleteVectorStore(@PathVariable("id") String vectorStoreId) {
        return quizzletService.deleteVectorStore(vectorStoreId);
    }

    @GetMapping(path = "/vector-stores", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<VectorStoreList> listVectorStores() {
        return quizzletService.listVectorStores();
    }


    @PostMapping(
            path = "/vector-store/{id}/generate",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.TEXT_EVENT_STREAM_VALUE
    )
    public Flux<ServerSentEvent<Object>> generateOnVectorStore(
            @PathVariable("id") String vectorStoreId,
            @RequestBody QuizzletAssistantRequestSettings settings
    ) {
        return quizzletService.quizRequestOnVectorStore(settings, vectorStoreId);
    }


    @GetMapping(path = "/files", produces = MediaType.APPLICATION_JSON_VALUE)
    public Mono<List<OpenAiFile>> listFiles() {
        return quizzletService.listFiles();
    }


    @DeleteMapping(path = "/files/{id}")
    public Mono<Void> deleteFile(@PathVariable("id") String fileId) {
        return quizzletService.deleteFile(fileId);
    }


    @PostMapping(
            path = "/files",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE
    )
    public Mono<List<OpenAiFile>> uploadFiles(
            @RequestPart(value = "files") Flux<FilePart> files,
            @RequestPart(value = "purpose", required = false) String purpose,
            @RequestPart(value = "expiresInSec", required = false) Long expiresInSec
    ) {
        return quizzletService.uploadFiles(
                files,
                purpose != null && !purpose.isBlank() ? purpose : "assistants",
                expiresInSec
        );
    }

    @PostMapping(
            path = "/files/generate",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.TEXT_EVENT_STREAM_VALUE
    )
    public Flux<ServerSentEvent<Object>> generateOnFiles(
            @RequestBody GenerateOnFilesRequest request
    ) {
        return quizzletService.quizRequestOnFiles(request);
    }
}
