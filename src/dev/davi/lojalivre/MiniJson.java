package dev.davi.lojalivre;

import java.io.IOException;
import java.io.Reader;

/** Leitor JSON em streaming, leve, sem carregar o indice inteiro na memoria. */
public class MiniJson {
    private final Reader in;
    private int pushed = -2;
    private long chars = 0;
    // Buffer proprio: ler caractere a caractere direto do InputStreamReader
    // (como a 0.1.0 fazia no aparelho) e lento demais para 79 MB de indice.
    private final char[] buf = new char[16384];
    private int bufPos = 0;
    private int bufLen = 0;
    private boolean eof = false;

    public MiniJson(Reader in) { this.in = in; }

    public long charsRead() { return chars; }

    private int nextChar() throws IOException {
        if (bufPos >= bufLen) {
            if (eof) return -1;
            bufLen = in.read(buf, 0, buf.length);
            bufPos = 0;
            if (bufLen < 0) { eof = true; bufLen = 0; return -1; }
        }
        chars++;
        return buf[bufPos++];
    }

    private int read() throws IOException {
        if (pushed != -2) { int c = pushed; pushed = -2; return c; }
        return nextChar();
    }

    private int peek() throws IOException {
        if (pushed == -2) pushed = nextChar();
        return pushed;
    }

    /** Pula um texto JSON sem montar a String (economiza CPU e memoria). */
    public void skipString() throws IOException {
        skipWs();
        if (read() != '"') throw new IOException("JSON invalido: esperado texto");
        while (true) {
            int c = read();
            if (c < 0) throw new IOException("JSON truncado em texto");
            if (c == '"') return;
            if (c == '\\') read();
        }
    }

    private void skipWs() throws IOException {
        int c;
        while ((c = peek()) == ' ' || c == '\n' || c == '\r' || c == '\t') read();
    }

    /** Proximo caractere estrutural sem consumir valor. */
    public int peekChar() throws IOException {
        skipWs();
        return peek();
    }

    public boolean consume(char expected) throws IOException {
        skipWs();
        if (peek() == expected) { read(); return true; }
        return false;
    }

    public void expect(char expected) throws IOException {
        if (!consume(expected)) throw new IOException("JSON invalido: esperado '" + expected + "'");
    }

    public String readString() throws IOException {
        skipWs();
        if (read() != '"') throw new IOException("JSON invalido: esperado texto");
        StringBuilder sb = new StringBuilder();
        while (true) {
            int c = read();
            if (c < 0) throw new IOException("JSON truncado em texto");
            if (c == '"') break;
            if (c == '\\') {
                int e = read();
                switch (e) {
                    case '"': sb.append('"'); break;
                    case '\\': sb.append('\\'); break;
                    case '/': sb.append('/'); break;
                    case 'b': sb.append('\b'); break;
                    case 'f': sb.append('\f'); break;
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case 'u': {
                        int code = 0;
                        for (int i = 0; i < 4; i++) {
                            int h = read();
                            code = (code << 4) + Character.digit((char) h, 16);
                        }
                        // pares surrogate sao anexados como dois chars, formando o caractere
                        sb.append((char) code);
                        break;
                    }
                    default: sb.append((char) e); break;
                }
            } else {
                sb.append((char) c);
            }
        }
        return sb.toString();
    }

    public String readNumberRaw() throws IOException {
        skipWs();
        StringBuilder sb = new StringBuilder();
        int c;
        while ((c = peek()) >= 0 && "-+0123456789.eE".indexOf(c) >= 0) sb.append((char) read());
        return sb.toString();
    }

    public long readLong() throws IOException {
        String raw = readNumberRaw();
        try { return (long) Double.parseDouble(raw); } catch (Exception e) { return 0; }
    }

    /** Le texto, numero, booleano ou null e devolve como texto (null vira ""). */
    public String readScalarAsString() throws IOException {
        int c = peekChar();
        if (c == '"') return readString();
        if (c == 't' || c == 'f' || c == 'n') {
            StringBuilder sb = new StringBuilder();
            while (Character.isLetter(peek())) sb.append((char) read());
            String w = sb.toString();
            return "null".equals(w) ? "" : w;
        }
        return readNumberRaw();
    }

    public void skipValue() throws IOException {
        int c = peekChar();
        if (c == '"') { skipString(); return; }
        if (c == '{') {
            read();
            if (consume('}')) return;
            while (true) {
                skipString();
                expect(':');
                skipValue();
                if (consume(',')) continue;
                expect('}');
                return;
            }
        }
        if (c == '[') {
            read();
            if (consume(']')) return;
            while (true) {
                skipValue();
                if (consume(',')) continue;
                expect(']');
                return;
            }
        }
        readScalarAsString();
    }
}
