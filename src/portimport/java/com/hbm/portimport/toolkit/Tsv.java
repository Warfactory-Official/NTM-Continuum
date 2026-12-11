package com.hbm.portimport.toolkit;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/**
 * Tab-separated tables on the classpath. {@code #} starts a comment line; a first line starting with {@code port_id} is a
 * header. Every row is padded to {@code columns}, so trailing empty columns may be left out.
 */
public final class Tsv {
    private Tsv() {}

    /** The rows of {@code resource} (an absolute classpath path), or none when it does not exist. */
    public static List<String[]> read(String resource, int columns) {
        return read(Tsv.class, resource, columns);
    }

    /** Read through {@code anchor}'s class loader: another mod's tables, which this module cannot see. */
    public static List<String[]> read(Class<?> anchor, String resource, int columns) {
        return read(anchor.getResourceAsStream(resource), columns, resource);
    }

    public static List<String[]> read(@Nullable InputStream stream, int columns, String name) {
        List<String[]> out = new ArrayList<>();
        if (stream == null) return out;
        try (InputStream in = stream; BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            boolean first = true;
            for (String line; (line = reader.readLine()) != null; ) {
                if (line.isBlank() || line.startsWith("#")) continue;
                if (first && line.startsWith("port_id")) {
                    first = false;
                    continue;
                }
                first = false;
                String[] cols = line.split("\t", -1);
                String[] row = Arrays.copyOf(cols, Math.max(columns, cols.length));
                for (int i = 0; i < row.length; i++) row[i] = row[i] == null ? "" : row[i].trim();
                out.add(row);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("table " + name, e);
        }
        return out;
    }
}
