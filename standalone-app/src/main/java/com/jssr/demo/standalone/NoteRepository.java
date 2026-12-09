package com.jssr.demo.standalone;

import java.util.List;

/** Storage contract: unique positive IDs, snapshot reads, and atomic add/delete operations. */
public interface NoteRepository {
    /** Returns a detached snapshot; ordering is unspecified. */
    List<Note> findAll();

    /** Stores the supplied text unchanged and returns its newly allocated note. */
    Note add(String text);

    /** Returns true only when an existing note was removed. */
    boolean delete(long id);
}
