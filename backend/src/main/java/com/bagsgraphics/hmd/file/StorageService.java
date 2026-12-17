package com.bagsgraphics.hmd.file;

import java.io.InputStream;

/** Where file bytes live. Local disk by default; add an S3 implementation when a host needs it. */
public interface StorageService {

    void put(String key, byte[] bytes);

    InputStream get(String key);

    void delete(String key);
}
