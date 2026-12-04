package org.love2d.android;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/** Never silently replace malformed bytes or unpaired UTF-16 surrogates. */
final class EditorTextCodec {
    private EditorTextCodec() {}

    static final class InvalidEncodingException extends IOException {
        InvalidEncodingException(CharacterCodingException cause) {
            super("Invalid UTF-8 text", cause);
        }
    }

    static String decode(byte[] data, int length) throws InvalidEncodingException {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(data, 0, length)).toString();
        } catch (CharacterCodingException e) {
            throw new InvalidEncodingException(e);
        }
    }

    static byte[] encode(String text) throws InvalidEncodingException {
        try {
            ByteBuffer encoded = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(CharBuffer.wrap(text));
            byte[] result = new byte[encoded.remaining()];
            encoded.get(result);
            return result;
        } catch (CharacterCodingException e) {
            throw new InvalidEncodingException(e);
        }
    }
}
