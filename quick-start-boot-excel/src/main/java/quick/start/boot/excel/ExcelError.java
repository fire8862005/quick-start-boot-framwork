package quick.start.boot.excel;

/** 不保留原始单元格值。columnNumber 从 1 开始，无法定位列时为 null。 */
public record ExcelError(int sheetNo, String sheetName, int rowNumber, Integer columnNumber, String field, Kind kind,
        String message) {

    public enum Kind {

        CONVERSION, VALIDATION, BUSINESS

    }
}
