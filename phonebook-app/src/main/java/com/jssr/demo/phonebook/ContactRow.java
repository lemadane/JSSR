package com.jssr.demo.phonebook;

import com.jssr.annotation.JssrComponent;
import com.jssr.core.SafeUrl;

@JssrComponent
public record ContactRow(Contact contact) {
    public SafeUrl editUrl() { return SafeUrl.of("/contacts/" + contact.id() + "/edit"); }
    public SafeUrl deleteUrl() { return SafeUrl.of("/contacts/" + contact.id() + "/delete"); }
    public SafeUrl phoneUrl() { return SafeUrl.of("tel:" + contact.phone().replaceAll("[^+0-9]", "")); }
    public SafeUrl emailUrl() { return SafeUrl.of("mailto:" + contact.email()); }

    public String render() {
        return """
                <tr>
                    <th scope="row">${contact.name}</th>
                    <td><a href="${phoneUrl}">${contact.phone}</a></td>
                    <td>@if (contact.email) {<a href="${emailUrl}">${contact.email}</a>} @else {<span class="muted">—</span>}</td>
                    <td class="actions">
                        <a class="edit" href="${editUrl}" aria-label="Edit ${contact.name}">Edit</a>
                        <form method="post" action="${deleteUrl}">
                            <button class="delete" type="submit" aria-label="Delete ${contact.name}">Delete</button>
                        </form>
                    </td>
                </tr>
                """;
    }
}
