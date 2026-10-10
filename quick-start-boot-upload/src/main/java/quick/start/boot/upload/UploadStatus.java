package quick.start.boot.upload;

import java.util.List;

public record UploadStatus(String uploadId, String fileName, long fileSize, long chunkSize, int totalChunks,
        boolean completed, List<Integer> uploadedChunks, String contentType) {
    public UploadStatus {
        uploadedChunks = List.copyOf(uploadedChunks);
    }
}
