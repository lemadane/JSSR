package com.jssr.demo.standalone;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public final class InMemoryNoteRepository
  implements NoteRepository {
    final ConcurrentHashMap<Long, Note> notes =
      new ConcurrentHashMap<>();
    final AtomicLong ids = new AtomicLong();

    @Override
    public List<Note> findAll() {
        return List.copyOf(
          notes.values());
    }

    @Override
    public Note add(String text) {
        Note note = new Note(
          ids.incrementAndGet(),
          text);
        notes.put(
          note.id(),
          note);
        return note;
    }

    @Override
    public boolean delete(long id) {
        return notes.remove(id) != null;
    }
}
