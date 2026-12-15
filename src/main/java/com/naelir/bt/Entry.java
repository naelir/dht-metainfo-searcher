package com.naelir.bt;

import java.nio.ByteBuffer;
import java.util.Objects;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.naelir.bt.TorrentMeta.Genre;
import com.naelir.dht.Converter;

public class Entry {
    private static final String ANY_HASH = "0000000000000000000000000000000000000000";
    public static final ByteBuffer FIRST_HASH = ByteBuffer.wrap(Converter.toArray(ANY_HASH));

    public static Entry ban(String name, String hash) {
        return new Entry(name, hash, 0, 0, 0, Genre.NA.name(), 0);
    }

    public static Entry crap(String hash) {
        return new Entry("c", hash, 0, 0, 0, Genre.NA.name(), 0);
    }
    
    public static Entry tooFar(String hash) {
        return new Entry("tf", hash, 0, 0, 0, Genre.NA.name(), 0);
    }

    public static Entry unresolved(String hash) {
        return new Entry("u", hash, 0, 0, 0, Genre.NA.name(), 0);
    }
    
    public static Entry lowPeers(String hash) {
        return new Entry("l", hash, 0, 0, 0, Genre.NA.getTxt(), 0);
    }

    public static Entry lowPeersFinal(String hash) {
        return new Entry("lf", hash, 0, 0, 0, Genre.NA.getTxt(), 0);
    }

    public static String toLine(Entry e) {
        String n = e.name.contains(",") ? e.name.replace(",", "_") : e.name;
        return String.format("%s,%s,%d,%d,%s", e.hash, n, e.fileCount, e.size, e.genre);
    }

    public static Entry fromLine(String e) {
        if (e.length() == 40) {
            return lowPeers(e);
        } else {
            String[] split = e.split(",");
            return new Entry(split[1], split[0], Integer.parseInt(split[2]), 0, Long.parseLong(split[3]), split[4], 0);
        }
    }

    @JsonProperty("n")
    public String name;
    @JsonProperty("h")
    public String hash;
    @JsonProperty("fc")
    public int fileCount;
    /** Unix epoch milliseconds */
    @JsonProperty("se")
    public long foundTime;
    @JsonProperty("sz")
    public long size;
    @JsonProperty("g")
    public String genre;
    @JsonProperty("p")
    public int peers;

    public Entry() {
    }

    public Entry(String name, String hash, int fileCount, long foundTime, long size, String genre, int peers) {
        this.name = name;
        this.hash = hash;
        this.fileCount = fileCount;
        this.foundTime = foundTime;
        this.size = size;
        this.genre = genre;
        this.peers = peers;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj)
            return true;
        if (obj == null)
            return false;
        if (getClass() != obj.getClass())
            return false;
        Entry other = (Entry) obj;
        return Objects.equals(this.hash, other.hash);
    }

    @Override
    public int hashCode() {
        return Objects.hash(this.hash);
    }
}