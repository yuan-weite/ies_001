package com.apamanshop.aos.batch.util.file;

import java.io.FileWriter;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * MS932 へ書けない文字の置換を検証する。
 */
public class Ms932FallbackWriterTest {

    public static void main(String[] args) throws Exception {
        Charset ms932 = Charset.forName("MS932");
        Charset sjis = Charset.forName("Shift_JIS");
        Charset windows31j = Charset.forName("windows-31j");

        // JDK の MS932 は U+2F49 を '?' にする。これが今回の文字化け。
        eqBytes(new byte[] {0x3F}, "\u2F49".getBytes(ms932));
        eq("\u6708", Ms932FallbackWriter.toEncodable("\u2F49", ms932));
        eqBytes(new byte[] {(byte) 0x8C, (byte) 0x8E},
                Ms932FallbackWriter.toEncodable("\u2F49", ms932).getBytes(ms932));
        eq("\u6708", Ms932FallbackWriter.toEncodable("\u2F49", windows31j));

        eq("\u5229\u7528\u6708\u984D", Ms932FallbackWriter.toEncodable("\u5229\u7528\u2F49\u984D", ms932));
        eq("\uFF11\u6708", Ms932FallbackWriter.toEncodable("\uFF11\u2F49", ms932));
        eq("\u3231\u6708", Ms932FallbackWriter.toEncodable("\u3231\u2F49", ms932));

        // すでに MS932 にある文字は NFKC しない（㈱→(株)、﨑→崎、Ａ→A、ｱ→ア にしない）
        eq("\u3231", Ms932FallbackWriter.toEncodable("\u3231", ms932));
        eq("\uFA11", Ms932FallbackWriter.toEncodable("\uFA11", ms932));
        eqBytes(new byte[] {(byte) 0xFA, (byte) 0xB1}, "\uFA11".getBytes(ms932));
        eq("\u9AD9", Ms932FallbackWriter.toEncodable("\u9AD9", ms932));
        eq("\uFF21", Ms932FallbackWriter.toEncodable("\uFF21", ms932));
        eq("\uFF71", Ms932FallbackWriter.toEncodable("\uFF71", ms932));
        eq("\u2160", Ms932FallbackWriter.toEncodable("\u2160", ms932));
        eq("\u2460", Ms932FallbackWriter.toEncodable("\u2460", ms932));
        eq("\uFF5E", Ms932FallbackWriter.toEncodable("\uFF5E", ms932));
        eq("\uFF0D", Ms932FallbackWriter.toEncodable("\uFF0D", ms932));
        eq("\u2015", Ms932FallbackWriter.toEncodable("\u2015", ms932));
        eq("\u2225", Ms932FallbackWriter.toEncodable("\u2225", ms932));

        // Java の MS932 が落とせない記号。Shift_JIS 側の同じバイトへ寄せる。
        eq("\uFF5E", Ms932FallbackWriter.toEncodable("\u301C", ms932));
        eqBytes(new byte[] {(byte) 0x81, 0x60},
                Ms932FallbackWriter.toEncodable("\u301C", ms932).getBytes(ms932));
        eq("\uFF0D", Ms932FallbackWriter.toEncodable("\u2212", ms932));
        eqBytes(new byte[] {(byte) 0x81, 0x7C},
                Ms932FallbackWriter.toEncodable("\u2212", ms932).getBytes(ms932));
        eq("\u2015", Ms932FallbackWriter.toEncodable("\u2014", ms932));
        eqBytes(new byte[] {(byte) 0x81, 0x5C},
                Ms932FallbackWriter.toEncodable("\u2014", ms932).getBytes(ms932));
        eq("\u2225", Ms932FallbackWriter.toEncodable("\u2016", ms932));
        eq("\u2015", Ms932FallbackWriter.toEncodable("\u2013", ms932));
        eq("\u2010", Ms932FallbackWriter.toEncodable("\u2010", ms932));
        eq("-", Ms932FallbackWriter.toEncodable("\u2011", ms932));

        // 簡体字。初 (U+521D) は MS932 にある。间・给・值 は無く、日本語の字形へ寄せる。
        eq("\u521D", Ms932FallbackWriter.toEncodable("\u521D", ms932));
        eq("\u9593", Ms932FallbackWriter.toEncodable("\u95F4", ms932));
        eqBytes(new byte[] {(byte) 0x8A, (byte) 0xD4},
                Ms932FallbackWriter.toEncodable("\u95F4", ms932).getBytes(ms932));
        eq("\u7D66", Ms932FallbackWriter.toEncodable("\u7ED9", ms932));
        eqBytes(new byte[] {(byte) 0x8B, (byte) 0x8B},
                Ms932FallbackWriter.toEncodable("\u7ED9", ms932).getBytes(ms932));
        eq("\u5024", Ms932FallbackWriter.toEncodable("\u503C", ms932));
        eqBytes(new byte[] {(byte) 0x92, 0x6C},
                Ms932FallbackWriter.toEncodable("\u503C", ms932).getBytes(ms932));
        eq("\u521D\u9593,\u7D66\u5024", Ms932FallbackWriter.toEncodable("\u521D\u95F4,\u7ED9\u503C", ms932));
        eq("\u521D\u95F4,\u7ED9\u503C",
                Ms932FallbackWriter.toEncodable("\u521D\u95F4,\u7ED9\u503C", StandardCharsets.UTF_8));

        // Shift_JIS では逆向きに、同じバイトになる字形を選ぶ
        eq("\u6708", Ms932FallbackWriter.toEncodable("\u2F49", sjis));
        eq("\u301C", Ms932FallbackWriter.toEncodable("\uFF5E", sjis));
        eqBytes(new byte[] {(byte) 0x81, 0x60},
                Ms932FallbackWriter.toEncodable("\uFF5E", sjis).getBytes(sjis));
        eq("\u2212", Ms932FallbackWriter.toEncodable("\uFF0D", sjis));
        eq("\u2014", Ms932FallbackWriter.toEncodable("\u2015", sjis));

        // 異体字セレクタとゼロ幅文字は '?' にせず落とす。結合濁点は合成する。
        eq("\u6A4B", Ms932FallbackWriter.toEncodable("\u6A4B\uDB40\uDD00", ms932));
        eq("\u6708\u984D", Ms932FallbackWriter.toEncodable("\u6708\u200B\u984D", ms932));
        eq("\u304C", Ms932FallbackWriter.toEncodable("\u304B\u3099", ms932));
        eq("?", Ms932FallbackWriter.toEncodable("\uD83D\uDE00", ms932));

        String nasty = "\u2F49\u301C\u2212\u2014\u2016\uFA11\u9AD9\u3231\uFF21\uFF71\u2160"
                + "\u6A4B\uDB40\uDD00\u304B\u3099\u200B\uD83D\uDE00";
        String converted = Ms932FallbackWriter.toEncodable(nasty, ms932);
        if (!ms932.newEncoder().canEncode(converted)) {
            throw new AssertionError("still unencodable: " + cps(converted));
        }

        for (int cp = 0x2F00; cp <= 0x2FD5; cp++) {
            String got = Ms932FallbackWriter.toEncodable(new String(Character.toChars(cp)), ms932);
            if (!ms932.newEncoder().canEncode(got)) {
                throw new AssertionError(String.format("U+%04X -> %s", cp, cps(got)));
            }
        }
        eq("\u4E00", Ms932FallbackWriter.toEncodable("\u2F00", ms932));

        String squareMm = "\u339C";
        if (ms932.newEncoder().canEncode(squareMm)) {
            eq(squareMm, Ms932FallbackWriter.toEncodable(squareMm, ms932));
        } else {
            eq("mm", Ms932FallbackWriter.toEncodable(squareMm, ms932));
        }

        eq(null, Ms932FallbackWriter.toEncodable(null, ms932));
        eq("", Ms932FallbackWriter.toEncodable("", ms932));
        eq("\u2F49\u301C", Ms932FallbackWriter.toEncodable("\u2F49\u301C", StandardCharsets.UTF_8));

        StringWriter untouched = new StringWriter();
        if (Ms932FallbackWriter.wrap(untouched, StandardCharsets.UTF_8) != untouched) {
            throw new AssertionError("UTF-8 wrapper should be a no-op");
        }

        String input = "\u5229\u7528\u2F49\u984D";
        StringWriter byChar = new StringWriter();
        try (Writer w = Ms932FallbackWriter.wrap(byChar, ms932)) {
            for (int i = 0; i < input.length(); i++) {
                w.write(input.charAt(i));
            }
        }
        eq("\u5229\u7528\u6708\u984D", byChar.toString());

        StringWriter bySlice = new StringWriter();
        try (Writer w = Ms932FallbackWriter.wrap(bySlice, ms932)) {
            w.write(input, 0, 2);
            w.write(input, 2, input.length() - 2);
        }
        eq("\u5229\u7528\u6708\u984D", bySlice.toString());

        StringWriter emojiSplit = new StringWriter();
        try (Writer w = Ms932FallbackWriter.wrap(emojiSplit, ms932)) {
            w.write(0xD83D);
            w.write(0xDE00);
        }
        eq("?", emojiSplit.toString());

        StringWriter pending = new StringWriter();
        try (Writer w = Ms932FallbackWriter.wrap(pending, ms932)) {
            w.write("\u2F49\uD83D");
            w.write("\uDE00");
        }
        eq("\u6708?", pending.toString());

        char[] padded = new char[] {'x', '\u2F49', 'y', '\u6708'};
        StringWriter offset = new StringWriter();
        try (Writer w = Ms932FallbackWriter.wrap(offset, ms932)) {
            w.write(padded, 1, 2);
            w.write(padded, 3, 1);
        }
        eq("\u6708y\u6708", offset.toString());

        Path path = Files.createTempFile("ms932-fallback", ".tsv");
        try {
            String line = "\u2F49\t\u301C\t\u2212\t\u2014\t\uFA11\n";
            try (Writer w = Ms932FallbackWriter.wrap(new FileWriter(path.toFile(), ms932), ms932)) {
                w.write(line);
            }
            String expected = "\u6708\t\uFF5E\t\uFF0D\t\u2015\t\uFA11\n";
            eq(expected, Files.readString(path, ms932));
            eqBytes(expected.getBytes(ms932), Files.readAllBytes(path));
        } finally {
            Files.deleteIfExists(path);
        }

        System.out.println("Ms932FallbackWriterTest OK");
    }

    private static void eq(Object expected, Object actual) {
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError("expected <" + show(expected) + "> but was <" + show(actual) + ">");
        }
    }

    private static void eqBytes(byte[] expected, byte[] actual) {
        if (!Arrays.equals(expected, actual)) {
            throw new AssertionError("expected bytes " + hex(expected) + " but was " + hex(actual));
        }
    }

    private static String show(Object value) {
        if (!(value instanceof String)) {
            return String.valueOf(value);
        }
        return value + " [" + cps((String) value) + "]";
    }

    private static String cps(String value) {
        StringBuilder sb = new StringBuilder();
        value.codePoints().forEach(cp -> sb.append(String.format("U+%04X ", cp)));
        return sb.toString();
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02X ", b));
        }
        return sb.toString();
    }
}
