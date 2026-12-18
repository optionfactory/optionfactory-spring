package net.optionfactory.spring.data.jpa.web.scrolling;

import java.util.Base64;

/// Turns the bytes of a scroll position into the text of the cursor a client receives, and back.
///
/// The position's format is the [ScrollPositionCodec]'s; the envelope decides what the client can
/// do with the cursor. [#plain()] leaves it readable and editable: a client sees the sort values of
/// the last row of each window, and the id, and can write a cursor of its own, which works as a
/// range filter on the sorted fields. An envelope that encrypts and authenticates makes the cursor
/// opaque; one over json-message-authentication is a few lines:
///
/// ```java
/// final var envelope = new CursorEnvelope() {
///     @Override
///     public String seal(byte[] position) {
///         return ops.encryptThenAuthenticate(position, Duration.ofHours(24));
///     }
///
///     @Override
///     public byte[] open(String cursor) {
///         try {
///             return ops.authenticateThenDecrypt(cursor, 0).value();
///         } catch (MessageAuthenticationError ex) {
///             throw new IllegalArgumentException(ex);
///         }
///     }
/// };
/// ```
///
/// See decision 0021 for when a cursor needs protecting.
public interface CursorEnvelope {

    /// @param position the encoded scroll position
    /// @return the cursor sent to the client
    String seal(byte[] position);

    /// @param cursor the cursor a client sent back
    /// @return the encoded scroll position
    /// @throws IllegalArgumentException when the cursor is rejected: malformed, altered or expired.
    /// It is answered as a bad request; any other exception is an error of the envelope
    byte[] open(String cursor);

    /// An envelope writing the position as unpadded base64url: the client can read the cursor and
    /// write one of its own.
    ///
    /// @return the plain envelope
    static CursorEnvelope plain() {
        return new CursorEnvelope() {
            @Override
            public String seal(byte[] position) {
                return Base64.getUrlEncoder().withoutPadding().encodeToString(position);
            }

            @Override
            public byte[] open(String cursor) {
                return Base64.getUrlDecoder().decode(cursor);
            }
        };
    }
}
