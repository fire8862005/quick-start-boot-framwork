package quick.start.boot.core.upload;

record UploadTask(String fileName, long fileSize, String fileHash, long chunkSize, int totalChunks) {

    long chunkBytes(int number) {
        if (number < 0 || number >= totalChunks) {
            throw new IllegalArgumentException("Invalid chunk number");
        }
        return Math.min(chunkSize, fileSize - number * chunkSize);
    }

}
