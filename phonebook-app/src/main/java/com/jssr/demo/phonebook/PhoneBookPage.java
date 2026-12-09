package com.jssr.demo.phonebook;

import com.jssr.annotation.JssrComponent;
import java.util.List;

@JssrComponent
public record PhoneBookPage(List<Contact> contacts, int total, String query, ContactForm form) {
    public String render() {
        return """
                <!doctype html>
                <html lang="en">
                <head>
                    <meta charset="UTF-8">
                    <meta name="viewport" content="width=device-width, initial-scale=1">
                    <title>Phone Book</title>
                    <link rel="stylesheet" href="/phonebook.css">
                </head>
                <body>
                    <main class="container">
                        <header class="page-header">
                            <div><p class="eyebrow">YOUR EVERYDAY DIRECTORY</p><h1>Phone Book<span>.</span></h1></div>
                            <span class="count">${total} contacts</span>
                        </header>
                        <div class="layout">
                            <section class="card directory" aria-label="Contact directory">
                                <form method="get" action="/contacts" class="search">
                                    <label class="sr-only" for="search">Search contacts</label>
                                    <input id="search" name="q" value="${query}" placeholder="Search name, phone, or email">
                                    <button type="submit">Search</button>
                                    @if (query) {<a href="/contacts">Clear</a>}
                                </form>
                                <ContactList contacts="${contacts}" />
                            </section>
                            ${form}
                        </div>
                        <footer>Demo contacts are kept in memory and reset when the app restarts.</footer>
                    </main>
                </body>
                </html>
                """;
    }
}
