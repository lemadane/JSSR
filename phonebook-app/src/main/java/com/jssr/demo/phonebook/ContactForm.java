package com.jssr.demo.phonebook;

import com.jssr.annotation.JssrComponent;
import com.jssr.core.SafeUrl;

@JssrComponent
public record ContactForm(long id, String name, String phone, String email, String error) {
    public SafeUrl action() { return SafeUrl.of(id == 0 ? "/contacts" : "/contacts/" + id + "/edit"); }
    public boolean editing() { return id != 0; }

    public String render() {
        return """
                <aside class="card editor">
                    @if (editing) {<h2>Edit contact</h2>} @else {<h2>Add a contact</h2>}
                    <p class="muted">Keep the people who matter close.</p>
                    @if (error) {<p class="error" role="alert">${error}</p>}
                    <form method="post" action="${action}">
                        <label for="name">Full name</label>
                        <input id="name" name="name" value="${name}" autocomplete="name" required maxlength="100">
                        <label for="phone">Phone number</label>
                        <input id="phone" name="phone" value="${phone}" type="tel" autocomplete="tel" required maxlength="40">
                        <label for="email">Email <span class="muted">(optional)</span></label>
                        <input id="email" name="email" value="${email}" type="email" autocomplete="email" maxlength="160">
                        <button class="primary" type="submit">@if (editing) {Save changes} @else {Add contact}</button>
                        @if (editing) {<a class="cancel" href="/contacts">Cancel</a>}
                    </form>
                </aside>
                """;
    }
}
