package com.apamanshop.aos.batch.util;

import java.io.FileWriter;
import java.io.IOException;
import java.io.Writer;
import java.nio.charset.Charset;
import java.util.List;

import com.apamanshop.aos.base.exception.SystemException;
import com.apamanshop.aos.batch.constants.StringConstantsEx;
import com.apamanshop.aos.batch.util.file.CsvFileUtils;
import com.apamanshop.aos.batch.util.file.CsvPreference;
import com.apamanshop.aos.batch.util.file.CsvPreference.Builder;
import com.apamanshop.aos.batch.util.file.Ms932FallbackWriter;
import com.opencsv.CSVWriter;
import com.opencsv.bean.StatefulBeanToCsv;
import com.opencsv.bean.StatefulBeanToCsvBuilder;

/**
 * CSVファイルに関するの共通API
 * 
 * @author IES_QUZHINAN
 *
 */
public class CsvFileLocalUtils extends CsvFileUtils {
	
	/**
     * CSVファイルを書き出す
     *
     * @param <Object> 対象オブジェクト
     * @param path     保存先
     * @param dataList データ
     * @param append boolean
     */
    @SuppressWarnings("hiding")
    public static <Object> void writeCsv(String path, List<Object> dataList, boolean append) {
        String[] emptyHeader = null;
        writeCsv(path, emptyHeader, dataList, StringConstantsEx.MS932, new Builder('\0', '\0', '\t', "\n").build(), append);
    }

	/**
	 * CSVファイルを書き出す
	 *
	 * @param <Object> 対象オブジェクト
	 * @param path     保存先
	 * @param header   データ
	 * @param dataList データ
	 * @param charset  文字コード
	 * @param append   boolean
	 */
    @SuppressWarnings("hiding")
    public static <Object> void writeCsv(String path, String[] header, List<Object> dataList, String charset, boolean append) {
    	writeCsv(path, header, dataList, StringConstantsEx.MS932, new Builder('\0', '\0', '\t', "\n").build(), append);
    }
	
	/**
     * CSVファイルを書き出す
     *
     * @param <Object>      対象オブジェクト
     * @param path          保存先
     * @param header        データ
     * @param dataList      データ
     * @param charset       文字コード
     * @param csvPreference CSVフォーマット
     * @param append boolean
     */
    @SuppressWarnings("hiding")
    public static <Object> void writeCsv(String path, String[] header, List<Object> dataList, String charset,
                                         CsvPreference csvPreference, boolean append) {
        Writer writer = null;
        CSVWriter csvWriter = null;
        try {
            Charset cs = Charset.forName(charset);
            // ⽉ (U+2F49) など、MS932 に無い文字を符号表にある文字へ寄せてから書く
            writer = Ms932FallbackWriter.wrap(new FileWriter(path, cs, append), cs);
            if (header != null) {
                csvWriter = new CSVWriter(writer, csvPreference.getDelimiterChar(), csvPreference.getQuoteChar(),
                        csvPreference.getEscapeChar(), csvPreference.getEndOfLineSymbols());
                csvWriter.writeNext(header);
            }

            StatefulBeanToCsv<Object> beanToCsv = new StatefulBeanToCsvBuilder<Object>(writer)
                    .withSeparator(csvPreference.getDelimiterChar()).withQuotechar(csvPreference.getQuoteChar())
                    .withEscapechar(csvPreference.getEscapeChar()).withLineEnd(csvPreference.getEndOfLineSymbols())
                    .build();
            beanToCsv.write(dataList);
        } catch (Exception e) {
            throw new SystemException(e);
        } finally {
            if (writer != null) {
                try {
                    writer.close();
                } catch (IOException e) {
                }
            }
            if (csvWriter != null) {
                try {
                    csvWriter.close();
                } catch (IOException e) {
                }
            }
        }
    }
}
