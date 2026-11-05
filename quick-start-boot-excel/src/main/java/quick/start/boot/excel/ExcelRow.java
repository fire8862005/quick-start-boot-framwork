package quick.start.boot.excel;

/** sheetNo 从 0 开始，rowNumber 为 Excel 中从 1 开始的实际行号，包含表头和空行。 */
public record ExcelRow<T>(int sheetNo, String sheetName, int rowNumber, T data) {
}
