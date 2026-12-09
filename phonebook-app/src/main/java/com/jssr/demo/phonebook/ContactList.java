package com.jssr.demo.phonebook;

import com.jssr.annotation.JssrComponent;
import java.util.List;

@JssrComponent
public record ContactList(List<Contact> contacts) {
    public String render() {
        return """
                <div class="table-scroll">
                    <table>
                        <caption class="sr-only">Your contacts</caption>
                        <thead><tr><th>Name</th><th>Phone</th><th>Email</th><th>Actions</th></tr></thead>
                        <tbody>
                            @for (contact : contacts) {
                                <ContactRow contact="${contact}" />
                            } @else {
                                <tr><td colspan="4" class="empty">No contacts found. Add a contact or try another search.</td></tr>
                            }
                        </tbody>
                    </table>
                </div>
                """;
    }
}
