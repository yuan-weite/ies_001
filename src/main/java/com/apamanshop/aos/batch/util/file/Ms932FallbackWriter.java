package com.apamanshop.aos.batch.util.file;

import java.io.FilterWriter;
import java.io.IOException;
import java.io.Writer;
import java.nio.CharBuffer;
import java.nio.charset.Charset;
import java.nio.charset.CharsetEncoder;
import java.text.Normalizer;
import java.util.Objects;

/**
 * MS932（Windows-31J）など、Unicode の全部を表せない文字セットへ書く Writer。
 * <p>
 * 符号化できない文字だけを、同じ文字セットで符号化できる形へ寄せる。符号化できる文字は変えない。
 * 康熙部首の「⽉」(U+2F49) は MS932 に無く、{@code FileWriter} がそのまま書くと
 * {@code ?} (0x3F) になる。NFKC では「月」(U+6708) になり、MS932 の 0x8C8E として書ける。
 * 「〜」(U+301C) や「−」(U+2212) のように Java の MS932 と Shift_JIS で対応が分かれる記号は、
 * 相手の符号表にある字形へ寄せる。簡体字の「间」「给」「值」は MS932 に無いので「間」「給」「値」にする。
 * 﨑・髙・㈱・全角英数・半角カナのように、すでに符号化できる文字はそのまま残す。
 */
public final class Ms932FallbackWriter extends FilterWriter {

    private final CharsetEncoder encoder;
    /** サロゲートの前半。0 のときは未保持。上位サロゲートは 0 にならない。 */
    private char pending;
    private boolean closed;

    private Ms932FallbackWriter(Writer out, Charset charset) {
        super(out);
        this.encoder = charset.newEncoder();
    }

    /**
     * {@code charset} で表せない文字を置換してから {@code out} へ書く Writer を返す。
     * UTF-8 / UTF-16 はそのまま {@code out} を返す。
     *
     * @param out     出力先。MS932 なら {@code FileWriter(path, ms932, append)} を渡す
     * @param charset 出力先が使う文字セット
     * @return 置換付き Writer、または {@code out} 自身
     */
    public static Writer wrap(Writer out, Charset charset) {
        Objects.requireNonNull(out, "out");
        Objects.requireNonNull(charset, "charset");
        if (out instanceof Ms932FallbackWriter || isUnicode(charset)) {
            return out;
        }
        return new Ms932FallbackWriter(out, charset);
    }

    /**
     * {@code value} を {@code charset} で符号化できる文字列へ寄せる。
     *
     * @param value   変換前。null または空ならそのまま返す
     * @param charset 出力文字セット
     * @return 符号化できる文字列
     */
    public static String toEncodable(String value, Charset charset) {
        Objects.requireNonNull(charset, "charset");
        if (value == null || value.isEmpty() || isUnicode(charset)) {
            return value;
        }
        return convert(value, charset.newEncoder());
    }

    @Override
    public void write(int c) throws IOException {
        write(new char[] {(char) c}, 0, 1);
    }

    @Override
    public void write(char[] cbuf, int off, int len) throws IOException {
        if (off < 0 || len < 0 || off > cbuf.length || len > cbuf.length - off) {
            throw new IndexOutOfBoundsException();
        }
        synchronized (lock) {
            writeLocked(cbuf, off, len);
        }
    }

    @Override
    public void write(String str, int off, int len) throws IOException {
        if (off < 0 || len < 0 || off > str.length() || len > str.length() - off) {
            throw new IndexOutOfBoundsException();
        }
        char[] cbuf = new char[len];
        str.getChars(off, off + len, cbuf, 0);
        write(cbuf, 0, len);
    }

    @Override
    public void flush() throws IOException {
        synchronized (lock) {
            if (!closed) {
                out.flush();
            }
        }
    }

    @Override
    public void close() throws IOException {
        synchronized (lock) {
            if (closed) {
                return;
            }
            closed = true;
            flushPending();
            super.close();
        }
    }

    private void writeLocked(char[] cbuf, int off, int len) throws IOException {
        if (closed) {
            throw new IOException("Stream closed");
        }
        if (len == 0) {
            return;
        }
        boolean hadPending = pending != 0;
        int end = off + len;
        char heldHigh = 0;
        if (Character.isHighSurrogate(cbuf[end - 1])) {
            heldHigh = cbuf[end - 1];
            end--;
        }
        if (!hadPending && heldHigh == 0 && encoder.canEncode(CharBuffer.wrap(cbuf, off, len))) {
            out.write(cbuf, off, len);
            return;
        }
        StringBuilder sb = new StringBuilder((hadPending ? 1 : 0) + Math.max(0, end - off));
        if (hadPending) {
            sb.append(pending);
            pending = 0;
        }
        if (end > off) {
            sb.append(cbuf, off, end - off);
        }
        pending = heldHigh;
        if (sb.length() > 0) {
            out.write(convert(sb.toString(), encoder));
        }
    }

    private void flushPending() throws IOException {
        if (pending == 0) {
            return;
        }
        char p = pending;
        pending = 0;
        out.write(convert(String.valueOf(p), encoder));
    }

    private static String convert(String value, CharsetEncoder encoder) {
        if (encoder.canEncode(value)) {
            return value;
        }
        StringBuilder sb = new StringBuilder(value.length());
        int last = -1;
        for (int i = 0; i < value.length(); ) {
            int cp = value.codePointAt(i);
            i += Character.charCount(cp);
            if (canEncode(encoder, cp)) {
                sb.appendCodePoint(cp);
                last = cp;
                continue;
            }
            int alt = alternative(encoder, cp);
            if (alt >= 0) {
                sb.appendCodePoint(alt);
                last = alt;
                continue;
            }
            String ch = new String(Character.toChars(cp));
            String nfkc = Normalizer.normalize(ch, Normalizer.Form.NFKC);
            if (!nfkc.equals(ch)) {
                String nested = convert(nfkc, encoder);
                if (!nested.isEmpty()) {
                    sb.append(nested);
                    last = nested.codePointBefore(nested.length());
                }
                continue;
            }
            if (isVariationSelector(cp) || Character.getType(cp) == Character.FORMAT) {
                continue;
            }
            if (last >= 0 && isCombiningMark(cp)) {
                String pair = new String(Character.toChars(last)) + ch;
                String composed = Normalizer.normalize(pair, Normalizer.Form.NFKC);
                if (!composed.equals(pair) && encoder.canEncode(composed)) {
                    sb.setLength(sb.length() - Character.charCount(last));
                    sb.append(composed);
                    last = composed.codePointBefore(composed.length());
                    continue;
                }
            }
            sb.append('?');
            last = '?';
        }
        return sb.toString();
    }

    /**
     * Java の MS932 と Shift_JIS でバイトが食い違う記号を、今の文字セットで符号化できる側へ寄せる。
     * 候補は優先順。符号化できるものだけを返す。
     *
     * @return 置換後のコードポイント。無ければ -1
     */
    private static int alternative(CharsetEncoder encoder, int cp) {
        switch (cp) {
            case 0x2212: // − MINUS SIGN → －
                return firstEncodable(encoder, 0xFF0D, 0x002D);
            case 0xFF0D: // － → −（Shift_JIS 側）
                return firstEncodable(encoder, 0x2212, 0x002D);
            case 0x301C: // 〜 WAVE DASH → ～
                return firstEncodable(encoder, 0xFF5E, 0x007E);
            case 0xFF5E: // ～ → 〜（Shift_JIS 側）
                return firstEncodable(encoder, 0x301C, 0x007E);
            case 0x2014: // — EM DASH → ―
                return firstEncodable(encoder, 0x2015, 0x002D);
            case 0x2015: // ― → —（Shift_JIS 側）
                return firstEncodable(encoder, 0x2014, 0x002D);
            case 0x2016: // ‖ → ∥
                return firstEncodable(encoder, 0x2225, 0x007C);
            case 0x2225: // ∥ → ‖（Shift_JIS 側）
                return firstEncodable(encoder, 0x2016, 0x007C);
            case 0x2012: // ‒ FIGURE DASH
            case 0x2013: // – EN DASH
                return firstEncodable(encoder, 0x2014, 0x2015, 0xFF0D, 0x002D);
            case 0x2010: // ‐ HYPHEN
            case 0x2011: // ‑ NON-BREAKING HYPHEN
                return firstEncodable(encoder, 0x002D);
            case 0x00A6: // ¦ → ￤
                return firstEncodable(encoder, 0xFFE4);
            case 0xFFE4:
                return firstEncodable(encoder, 0x00A6);
            case 0x2223: // ∣ → ｜
                return firstEncodable(encoder, 0xFF5C, 0x007C);
            case 0xFF5C:
                return firstEncodable(encoder, 0x2223, 0x007C);
            case 0x3030: // 〰 WAVY DASH → 〜 / ～
                return firstEncodable(encoder, 0x301C, 0xFF5E, 0x007E);
            case 0x95F4: // 间 → 間
                return firstEncodable(encoder, 0x9593);
            case 0x7ED9: // 给 → 給
                return firstEncodable(encoder, 0x7D66);
            case 0x503C: // 值 → 値
                return firstEncodable(encoder, 0x5024);
            default:
                return -1;
        }
    }

    private static int firstEncodable(CharsetEncoder encoder, int... codePoints) {
        for (int cp : codePoints) {
            if (canEncode(encoder, cp)) {
                return cp;
            }
        }
        return -1;
    }

    private static boolean canEncode(CharsetEncoder encoder, int cp) {
        if (Character.isBmpCodePoint(cp)) {
            return encoder.canEncode((char) cp);
        }
        return encoder.canEncode(new String(Character.toChars(cp)));
    }

    private static boolean isVariationSelector(int cp) {
        return (cp >= 0xFE00 && cp <= 0xFE0F) || (cp >= 0xE0100 && cp <= 0xE01EF);
    }

    private static boolean isCombiningMark(int cp) {
        int type = Character.getType(cp);
        return type == Character.NON_SPACING_MARK
                || type == Character.COMBINING_SPACING_MARK
                || type == Character.ENCLOSING_MARK;
    }

    private static boolean isUnicode(Charset charset) {
        String name = charset.name();
        return "UTF-8".equals(name)
                || "UTF-16".equals(name)
                || "UTF-16BE".equals(name)
                || "UTF-16LE".equals(name)
                || "UTF-32".equals(name)
                || "UTF-32BE".equals(name)
                || "UTF-32LE".equals(name);
    }
}
