package com.example.cjoagent.layer.application.port.outbound;

import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;
import java.util.UUID;

public interface OriginalCsvStoragePort {
    // Returns false when the key already exists. The caller owns the input stream.
    boolean create(UUID importId, InputStream content, long contentLength) throws IOException;

    // The caller closes the returned stream. An absent object is reported as FileNotFoundException.
    InputStream open(UUID importId) throws IOException;

    static String objectKey(UUID importId) {
        return "imports/" + Objects.requireNonNull(importId) + "/original.csv";
    }
}
