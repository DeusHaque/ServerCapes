package io.haque.servercapes.catalog;

/** One loaded cape: its ID, the file's bytes and their SHA-256. */
public record Cape(String id, byte[] png, String hash) {
}
