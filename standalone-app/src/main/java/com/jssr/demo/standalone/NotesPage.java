package com.jssr.demo.standalone;

import java.util.List;

import com.jssr.annotation.JssrComponent;

@JssrComponent
public record NotesPage(
  List<Note> notes,
  String query,
  String draft,
  String error) {

    public String render() {
        return """
                <!doctype html>
                <html
                  lang="en">
                  <head>
                    <meta
                      charset="UTF-8">
                    <meta
                      name="viewport"
                      content="width=device-width, initial-scale=1">
                    <title>Little Notes</title>
                    <link
                      rel="stylesheet"
                      href="/style.css">
                  </head>
                  <body>
                    <main>
                      <header>
                        <p
                          class="eyebrow">
                          A PLACE FOR YOUR THOUGHTS
                        </p>
                        <h1>Little Notes.</h1>
                        <p>
                          Small reminders. Fresh ideas. Everything in one place.
                        </p>
                      </header>

                      <section
                        class="composer"
                        aria-label="New note">
                        @if (error) {
                          <p
                            class="error"
                            role="alert">
                            ${error}
                          </p>
                        }
                        <form
                          method="post"
                          action="/notes">
                          <label
                            for="text">
                            Write a note
                          </label>
                          <textarea
                            id="text"
                            name="text"
                            rows="3"
                            maxlength="500"
                            required>${draft}</textarea>
                          <button
                            class="primary"
                            type="submit">
                            Add note
                          </button>
                        </form>
                      </section>

                      <form
                        class="search"
                        method="get"
                        action="/">
                        <label
                          for="q">
                          Find a note
                        </label>
                        <input
                          id="q"
                          name="q"
                          value="${query}"
                          placeholder="Search your notes">
                        <button
                          type="submit">
                          Search
                        </button>
                        @if (query) {
                          <a
                            href="/">
                            Clear
                          </a>
                        }
                      </form>

                      <section
                        class="notes"
                        aria-label="Notes">
                        @for (note : notes) {
                          <NoteCard
                            note="${note}" />
                        } @else {
                          <p
                            class="empty">
                            No notes found. Write something to get started.
                          </p>
                        }
                      </section>

                      <footer>
                        Notes are stored in memory and reset when the app restarts.
                      </footer>
                    </main>
                  </body>
                </html>
                """;
    }
}
