package quick.start.boot.core.upload;

/** fileName 仅用作展示；fileHash 为整个文件的 SHA-256。 */
public record UploadRequest(String fileName, long fileSize, String fileHash, long chunkSize) {
}
