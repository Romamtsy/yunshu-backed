package com.cool.modules.tiktok.service.util;

import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.eventusermodel.XSSFReader;
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler;
import org.apache.poi.xssf.model.SharedStrings;
import org.apache.poi.xssf.model.StylesTable;
import org.apache.poi.xssf.usermodel.XSSFComment;
import org.apache.poi.util.XMLHelper;
import org.xml.sax.InputSource;
import org.xml.sax.XMLReader;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 巨量后台导出的 xlsx 可能把 sheet dimension 写成 A1，但实际有完整行数据。
 * 使用 POI SAX 逐行读取，避免普通 reader 依赖错误 dimension 后只读到表头。
 */
public final class ChuanChuanExcelRowReader {

    private ChuanChuanExcelRowReader() {
    }

    public static List<Map<String, Object>> readFirstSheet(InputStream inputStream) {
        try (OPCPackage pkg = OPCPackage.open(inputStream)) {
            XSSFReader reader = new XSSFReader(pkg);
            StylesTable styles = reader.getStylesTable();
            SharedStrings sharedStrings = reader.getSharedStringsTable();
            XSSFReader.SheetIterator sheets = (XSSFReader.SheetIterator) reader.getSheetsData();
            if (!sheets.hasNext()) {
                return List.of();
            }
            try (InputStream sheet = sheets.next()) {
                SheetCollector collector = new SheetCollector();
                XMLReader parser = XMLHelper.newXMLReader();
                parser.setContentHandler(new XSSFSheetXMLHandler(
                        styles,
                        null,
                        sharedStrings,
                        collector,
                        new DataFormatter(),
                        false
                ));
                parser.parse(new InputSource(sheet));
                return collector.rows;
            }
        } catch (Exception e) {
            throw new RuntimeException("Read chuan chuan xlsx failed: " + e.getMessage(), e);
        }
    }

    private static class SheetCollector implements XSSFSheetXMLHandler.SheetContentsHandler {
        private final List<String> headers = new ArrayList<>();
        private final List<Map<String, Object>> rows = new ArrayList<>();
        private Map<String, Object> currentRow;
        private int currentRowNum;

        @Override
        public void startRow(int rowNum) {
            currentRowNum = rowNum;
            currentRow = rowNum == 0 ? null : new HashMap<>();
        }

        @Override
        public void endRow(int rowNum) {
            if (rowNum > 0 && currentRow != null && currentRow.values().stream().anyMatch(this::hasText)) {
                rows.add(currentRow);
            }
        }

        @Override
        public void cell(String cellReference, String formattedValue, XSSFComment comment) {
            int columnIndex = new CellReference(cellReference).getCol();
            if (currentRowNum == 0) {
                while (headers.size() <= columnIndex) {
                    headers.add(null);
                }
                headers.set(columnIndex, formattedValue);
                return;
            }
            if (columnIndex < headers.size()) {
                String header = headers.get(columnIndex);
                if (header != null && !header.isBlank()) {
                    currentRow.put(header, formattedValue);
                }
            }
        }

        private boolean hasText(Object value) {
            return value != null && !String.valueOf(value).isBlank();
        }
    }
}
