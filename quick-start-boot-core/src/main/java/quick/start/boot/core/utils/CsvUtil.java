/*
 * Copyright 2024 FA-Software (Shanghai) Co., Ltd. All Rights Reserved.
 *
 * Licensed under the FA-Software License, Version 1.0;
 * https://www.fa-software.com/licenses/LICENSE-1.0
 */

package quick.start.boot.core.utils;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.opencsv.CSVWriter;
import com.opencsv.bean.ColumnPositionMappingStrategy;
import com.opencsv.bean.CsvToBeanBuilder;
import com.opencsv.bean.HeaderColumnNameMappingStrategy;
import com.opencsv.bean.StatefulBeanToCsv;
import com.opencsv.bean.StatefulBeanToCsvBuilder;
import com.opencsv.enums.CSVReaderNullFieldIndicator;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CsvUtil {
    private static final Logger log = LoggerFactory.getLogger(CsvUtil.class);
    private static final char DEFAULT_SEPARATOR = CSVWriter.DEFAULT_SEPARATOR;

    /**
     * 从输入流读取CSV数据
     * @param inputStream 输入流
     * @param clazz 目标类
     * @param <T> 泛型
     * @return 泛型bean集合
     */
    public static <T> List<T> getCsvData(InputStream inputStream, Class<T> clazz) {
        return getCsvData(inputStream, clazz, DEFAULT_SEPARATOR);
    }

    /**
     * 解析csv文件并转成bean
     * @param filePath csv文件路径
     * @param clazz 目标类
     * @param <T> 泛型
     * @return 泛型bean集合
     */
    public static <T> List<T> getCsvData(Path filePath, Class<T> clazz) {
        return getCsvData(filePath, clazz, DEFAULT_SEPARATOR);
    }

    /**
     * 将java对象转为csv文件导出
     * @param filePath 输出文件路径
     * @param list 数据列表
     * @param <T> 泛型
     */
    public static <T> void writeCSVFile(Path filePath, List<T> list) {
        writeCSVFile(filePath, list, DEFAULT_SEPARATOR, null);
    }

    /**
     * 解析csv文件并转成bean
     * @param filePath csv文件路径
     * @param clazz 目标类
     * @param separator 分隔符
     * @param <T> 泛型
     * @return 泛型bean集合
     */
    private static <T> List<T> getCsvData(Path filePath, Class<T> clazz, char separator) {
        try (BufferedReader reader = Files.newBufferedReader(filePath, StandardCharsets.UTF_8)) {
            HeaderColumnNameMappingStrategy<T> strategy = new HeaderColumnNameMappingStrategy<>();
            strategy.setType(clazz);

            return new CsvToBeanBuilder<T>(reader)
                    .withSeparator(separator)
                    .withQuoteChar(CSVWriter.DEFAULT_QUOTE_CHARACTER)
                    .withMappingStrategy(strategy)
                    .withFieldAsNull(CSVReaderNullFieldIndicator.BOTH)
                    .build()
                    .parse();
        } catch (IOException e) {
            log.error("Failed to read csv file: {}", filePath, e);
            throw new RuntimeException(e);
        }
    }

    /**
     * 将java对象转为csv文件导出
     * @param filePath 输出文件路径
     * @param list 数据列表
     * @param separator 分隔符
     * @param header 自定义标题行
     * @param <T> 泛型
     */
    private static <T> void writeCSVFile(Path filePath, List<T> list, char separator, String[] header) {
        if (list == null || list.isEmpty()) {
            log.warn("Attempt to write empty data to CSV file: {}", filePath);
            return;
        }

        try (BufferedWriter writer = Files.newBufferedWriter(filePath, StandardCharsets.UTF_8)) {
            StatefulBeanToCsv<T> beanToCsv;

            if (header != null && header.length > 0) {
                ColumnPositionMappingStrategy<T> strategy = new ColumnPositionMappingStrategy<>();
                strategy.setType((Class<? extends T>) list.get(0).getClass());
                strategy.setColumnMapping(header);

                beanToCsv = new StatefulBeanToCsvBuilder<T>(writer)
                        .withMappingStrategy(strategy)
                        .withSeparator(separator)
                        .withQuotechar(CSVWriter.DEFAULT_QUOTE_CHARACTER)
                        .build();
            } else {
                beanToCsv = new StatefulBeanToCsvBuilder<T>(writer)
                        .withSeparator(separator)
                        .withQuotechar(CSVWriter.DEFAULT_QUOTE_CHARACTER)
                        .withOrderedResults(true)
                        .build();
            }

            beanToCsv.write(list);
        } catch (Exception e) {
            log.error("Failed to write csv file: {}", filePath, e);
            throw new RuntimeException(e);
        }
    }

    /**
     * 从输入流读取CSV数据
     * @param inputStream 输入流
     * @param clazz 目标类
     * @param <T> 泛型
     * @return 泛型bean集合
     */
    private static <T> List<T> getCsvData(InputStream inputStream, Class<T> clazz, char separator) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            HeaderColumnNameMappingStrategy<T> strategy = new HeaderColumnNameMappingStrategy<>();
            strategy.setType(clazz);

            return new CsvToBeanBuilder<T>(reader)
                    .withSeparator(separator)
                    .withQuoteChar(CSVWriter.DEFAULT_QUOTE_CHARACTER)
                    .withMappingStrategy(strategy)
                    .withFieldAsNull(CSVReaderNullFieldIndicator.BOTH)
                    .build()
                    .parse();
        } catch (IOException e) {
            log.error("Failed to read csv from input stream.", e);
            throw new RuntimeException(e);
        }
    }
}
