package com.naelir.fs;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.Set;

import org.apache.commons.lang3.RandomStringUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.naelir.bt.Entry;

public class FileDB implements IFileDB {
    public static final Logger logger = LogManager.getLogger(FileDB.class);
    private static final String SEP = ",";
    private static final int SHARD_PREFIX_LEN = 4;
    public static final ObjectMapper MAPPER = new ObjectMapper();
    static final Path HOME = Paths.get(System.getProperty("user.home")).resolve("dht-meta");
    static final Path BASE_DIR = HOME.resolve("filedb");
    static final Path UNRESOLVED = HOME.resolve("toofar");

    public static void push(String file) {
        Path path = HOME.resolve(file);
        int i = 0;
        try (
                IFileDB db = of();
                BufferedReader reader = Files.newBufferedReader(path)
        ) {
            String line;
            while ((line = reader.readLine()) != null) {
                i++;
                Entry value = MAPPER.readValue(line, Entry.class);
                db.insert(value);
            }
            System.out.println(i);
        } catch (Exception e) {
            logger.error("on line {}", i, e);
        }
    }
    
    public static IFileDB of() throws IOException {
        Files.createDirectories(BASE_DIR);
        Files.createDirectories(HOME);
        Path fine = HOME.resolve("fine.txt");
        String other = "unresolved.txt".concat(RandomStringUtils.randomAlphanumeric(8));
        Path failtoresolve = HOME.resolve(other);
        String r = "resolved.txt".concat(RandomStringUtils.randomAlphanumeric(8));
        Path resolved = HOME.resolve(r);
        BufferedWriter fw = Files.newBufferedWriter(fine, java.nio.file.StandardOpenOption.APPEND, java.nio.file.StandardOpenOption.CREATE);
        BufferedWriter ftrw = Files.newBufferedWriter(failtoresolve, java.nio.file.StandardOpenOption.APPEND, java.nio.file.StandardOpenOption.CREATE);
        BufferedWriter rw = Files.newBufferedWriter(resolved, java.nio.file.StandardOpenOption.APPEND, java.nio.file.StandardOpenOption.CREATE);
        return new FileDB(fw, ftrw, rw);
    }

    /** Returns the shard file for the given prefix string (first {@value #SHARD_PREFIX_LEN} chars of hash, uppercase). */
    private static Path shardPath(String prefix) {
        return BASE_DIR.resolve(prefix.toUpperCase() + ".txt");
    }

    /**
     * Returns the shard prefix for the given record id (first {@value #SHARD_PREFIX_LEN} characters, uppercased).
     */
    private static String shardPrefixForId(String id) {
        if (id.length() < SHARD_PREFIX_LEN)
            throw new IllegalArgumentException("id must be at least " + SHARD_PREFIX_LEN + " characters long, got: '" + id + "'");
        return id.substring(0, SHARD_PREFIX_LEN).toUpperCase();
    }

    private BufferedWriter fineWriter;
    private BufferedWriter unresolvedWriter;
    private BufferedWriter resolvedWriter;

    private FileDB(BufferedWriter dr, BufferedWriter udr, BufferedWriter rw) {
        this.fineWriter = dr;
        this.unresolvedWriter = udr;
        this.resolvedWriter = rw;
    }

    @Override
    public void close() throws Exception {
        fineWriter.close();
        unresolvedWriter.close();
        resolvedWriter.close();
    }
    
    @Override
    public void insert(Entry fr) {
        try {
            String prefix = shardPrefixForId(fr.hash);
            Path shard = shardPath(prefix);
            try (BufferedWriter writer = Files.newBufferedWriter(shard, java.nio.file.StandardOpenOption.APPEND, java.nio.file.StandardOpenOption.CREATE)) {
                String line = Entry.toLine(fr);
                writer.write(line);
                writer.newLine();
                
                resolve(fr);
            }
            
        } catch (Exception e) {
            logger.error("cannot save", e);
        }
    }

    void resolve(Entry fr) {
        try {
            String line = Entry.toLine(fr);
            resolvedWriter.write(line);
            resolvedWriter.newLine();
            resolvedWriter.flush();
        } catch (Exception e) {
            logger.error("cannot save", e);
        }
    }
    
    /**
     * Replaces the line whose hash matches {@code fr.hash} within its shard with the serialized
     * form of {@code fr}. If no matching line is found, the entry is appended (same behavior as
     * {@link #insert(Entry)}).
     */
    @Override
    public void update(Entry fr) {
        try {
            String prefix = shardPrefixForId(fr.hash);
            Path shard = shardPath(prefix);
            if (!Files.exists(shard)) {
                insert(fr);
                return;
            }
            java.util.List<String> lines = Files.readAllLines(shard);
            String newLine = Entry.toLine(fr);
            boolean replaced = false;
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i);
                int sep = line.indexOf(SEP);
                if (sep >= 0 && line.substring(0, sep).equalsIgnoreCase(fr.hash)) {
                    lines.set(i, newLine);
                    replaced = true;
                    break;
                }
            }
            if (!replaced) {
                lines.add(newLine);
            }
            Files.write(shard, lines, java.nio.file.StandardOpenOption.TRUNCATE_EXISTING, java.nio.file.StandardOpenOption.CREATE,
                    java.nio.file.StandardOpenOption.WRITE);
        } catch (Exception e) {
            logger.error("cannot update", e);
        }
    }

    @Override
    public void fine(Entry fr) {
        try {
            fineWriter.write(Entry.toLine(fr));
            fineWriter.newLine();
            fineWriter.flush();
        } catch (Exception e) {
            logger.error("cannot save", e);
        }
    }
    
    @Override
    public void insertUnresolved(String hash) {
        try {
            unresolvedWriter.write(Entry.toLine(Entry.unresolved(hash)));
            unresolvedWriter.newLine();
            unresolvedWriter.flush();
        } catch (Exception e) {
            logger.error("cannot save", e);
        }
    }
    

    public Entry get(String hash) {
        String prefix = shardPrefixForId(hash);
        Path shard = shardPath(prefix);
        if (!Files.exists(shard))
            return null;
        try (BufferedReader reader = Files.newBufferedReader(shard)) {
            String line;
            while ((line = reader.readLine()) != null) {
                int sep = line.indexOf(SEP);
                if (sep >= 0 && line.substring(0, sep).equalsIgnoreCase(hash)) {
                    return Entry.fromLine(line);
                }
            }
        } catch (IOException e) {
            logger.error("cannot check contains for hash {}", hash, e);
        }
        return null;
    }
    
    @Override
    public Set<Entry> readScrape(String path) {
        Set<Entry> result = new HashSet<>();
        int i = 0;
        try (BufferedReader reader = Files.newBufferedReader(UNRESOLVED.resolve(path))) {
            String line;
            while ((line = reader.readLine()) != null) {
                i++;
                result.add(Entry.fromLine(line));                
            }
        } catch (Exception e) {
            logger.error("on line {}", i);
        }
        return result;
    }
    

    @Override
    public void writeScrape(Set<Entry> set) {
        try {
            Set<Entry> copyOf = Set.copyOf(set);
            for (Entry e : copyOf) {
                unresolvedWriter.append(Entry.toLine(e));
                unresolvedWriter.newLine();
            }
            unresolvedWriter.flush();

        } catch (Exception e) {
            logger.error("error when writing scrapes", e);
        }
    }

    @Override
    public Set<Entry> readResolved(String name) {
        Set<Entry> result = new HashSet<>();

        try {
            Files.walk(BASE_DIR).filter(p -> p.getFileName().toString().startsWith(name)).forEach(p -> {
                int i = 0;
                try (BufferedReader reader = Files.newBufferedReader(p)) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        i++;
                        Entry fromLine = Entry.fromLine(line);
                        result.remove(fromLine);
                        result.add(fromLine);
                    }
                } catch (Exception e) {
                    logger.error("on line {}, in file {}", i, p.getFileName(), e);
                }
            });
        } catch (Exception e) {
            logger.error("error while iterating file", e);
        }
        return result;
    }
    
    @Override
    public Set<Entry> readUnresolved(String name) {
        Set<Entry> result = new HashSet<>();

        try {
            Files.walk(BASE_DIR).filter(p -> p.getFileName().toString().startsWith(name)).forEach(p -> {
                int i = 0;
                try (BufferedReader reader = Files.newBufferedReader(p)) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        i++;
                        Entry fromLine = Entry.fromLine(line);
                        if (fromLine.name.equals("l") || fromLine.name.equals("u")  || fromLine.name.equals("lptr") || fromLine.name.equals("uptr")) {
                            result.add(fromLine);
                        } else if (fromLine.name.equals("skip")) {
                            result.remove(fromLine);
                        }
                    }
                } catch (Exception e) {
                    logger.error("on line {}, in file {}", i, p.getFileName(), e);
                }
            });
        } catch (Exception e) {
            logger.error("error while iterating file", e);
        }
        return result;
    }

}