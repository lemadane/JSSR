package com.jssr.demo.standalone;

import com.jssr.annotation.JssrComponent;
import com.jssr.core.SafeUrl;

@JssrComponent
public record NoteCard(Note note) {

    public SafeUrl deleteUrl() {
        return SafeUrl.of(
          "/notes/" + note.id() + "/delete");
    }

    public String render() {
        return """
                <article
                  class="note">
                  <p>${note.text}</p>
                  <form
                    method="post"
                    action="${deleteUrl}">
                    <button
                      type="submit">
                      Delete note
                    </button>
                  </form>
                </article>
                """;
    }
}
