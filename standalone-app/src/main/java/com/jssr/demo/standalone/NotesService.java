package com.jssr.demo.standalone;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Note use cases, independent of HTTP and rendering. */
public final class NotesService {
    final NoteRepository repository;

    public NotesService(NoteRepository repository) {
        this.repository = Objects.requireNonNull(repository);
    }

    public List<Note> search(String query) {
        String needle = query.toLowerCase(Locale.ROOT);
        return repository.findAll()
          .stream()
          .filter(
            note -> note.text()
              .toLowerCase(Locale.ROOT)
              .contains(needle))
          .sorted(
            Comparator.comparingLong(Note::id)
              .reversed())
          .toList();
    }

    public AddResult add(String input) {
        String text = input.trim();
        if (text.isEmpty() || text.length() > 500) {
            return new AddResult(
              text,
              "Enter a note between 1 and 500 characters.");
        }
        repository.add(text);
        return new AddResult(
          text,
          "");
    }

    public boolean delete(long id) {
        return repository.delete(id);
    }

    public record AddResult(
      String text,
      String error) {
        public boolean accepted() {
            return error.isEmpty();
        }
    }
}
