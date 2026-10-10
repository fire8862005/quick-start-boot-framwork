package quick.start.boot.core.upload;

record UploadTask(String fileName, long fileSize, String fileHash, long chunkSize, int totalChunks,
        String contentType) {

    long chunkBytes(int number) {
        if (number < UploadOperations.FIRST_CHUNK_NUMBER || number > totalChunks) {
            throw new IllegalArgumentException("Invalid chunk number");
        }
        return Math.min(chunkSize, fileSize - (number - UploadOperations.FIRST_CHUNK_NUMBER) * chunkSize);
    }

}
