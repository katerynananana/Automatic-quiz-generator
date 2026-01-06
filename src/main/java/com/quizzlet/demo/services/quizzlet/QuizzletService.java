package com.quizzlet.demo.services.quizzlet;


import com.quizzlet.demo.services.quizzlet.model.*;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.web.multipart.MultipartFile;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;

public interface QuizzletService {

    Mono<OpenAiThread> createThread();
    Mono<ThreadDeleteResponse> closeThread(String threadId);
    Workspace getWorkspaceByAssistantThreadId(String threadId);

    QuizzletAssistantResponse sendQuizRequest(QuizzletAssistantRequestSettings settings, String threadId);

    Mono<OpenAiFile> uploadFile(MultipartFile file, String purpose, String fileName, Long expiresInSec);
    OpenAiFile uploadFileFromWorkspace(MultipartFile file, String purpose, String fileName, String expiresInSec, String threadId);

    Flux<ServerSentEvent<Object>> singleQuizRequest(QuizzletAssistantRequestSettings settings, Flux<FilePart> files);

    Mono<VectorStore> createVectorStoreWithFiles(String name, Flux<FilePart> files);

    Mono<Void> deleteVectorStore(String vectorStoreId);

    Mono<VectorStoreList> listVectorStores();

    Flux<ServerSentEvent<Object>> quizRequestOnVectorStore(QuizzletAssistantRequestSettings settings, String vectorStoreId);

    Mono<List<OpenAiFile>> listFiles();

    Mono<Void> deleteFile(String fileId);

    Mono<List<OpenAiFile>> uploadFiles(Flux<FilePart> files, String purpose, Long expiresInSec);

    Flux<ServerSentEvent<Object>> quizRequestOnFiles(GenerateOnFilesRequest request);
}
