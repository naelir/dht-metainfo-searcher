package com.naelir.fs;

import java.util.Set;

import com.naelir.bt.Entry;

public interface IFileDB extends AutoCloseable {
    void close() throws Exception;

    void insert(Entry fr);

    void update(Entry fr);

    void fine(Entry fr);

    void insertUnresolved(String hash);

    Entry get(String hash);

    Set<Entry> readScrape(String path);

    void writeScrape(Set<Entry> set);

    Set<Entry> readResolved(String substring);
    Set<Entry> readUnresolved(String substring);
}