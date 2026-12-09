package com.jssr.demo.phonebook;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.net.URI;

@RestController
@RequestMapping(produces = MediaType.TEXT_HTML_VALUE)
public class PhoneBookController {
    private final ContactStore store;
    public PhoneBookController(ContactStore store) { this.store = store; }

    @GetMapping({"/", "/contacts"})
    public PhoneBookPage list(@RequestParam(name = "q", defaultValue = "") String query) {
        return page(query.trim(), new ContactForm(0, "", "", "", ""));
    }

    @GetMapping("/contacts/{id}/edit")
    public PhoneBookPage edit(@PathVariable("id") long id) {
        Contact contact = required(id);
        return page("", new ContactForm(id, contact.name(), contact.phone(), contact.email(), ""));
    }

    @PostMapping(path = "/contacts", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<PhoneBookPage> add(@RequestParam("name") String name,
            @RequestParam("phone") String phone, @RequestParam(name = "email", defaultValue = "") String email) {
        return save(0, name.trim(), phone.trim(), email.trim());
    }

    @PostMapping(path = "/contacts/{id}/edit", consumes = MediaType.APPLICATION_FORM_URLENCODED_VALUE)
    public ResponseEntity<PhoneBookPage> update(@PathVariable("id") long id, @RequestParam("name") String name,
            @RequestParam("phone") String phone, @RequestParam(name = "email", defaultValue = "") String email) {
        required(id);
        return save(id, name.trim(), phone.trim(), email.trim());
    }

    @PostMapping("/contacts/{id}/delete")
    public ResponseEntity<Void> delete(@PathVariable("id") long id) {
        if (!store.delete(id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Contact not found");
        return ResponseEntity.status(HttpStatus.SEE_OTHER).location(URI.create("/contacts")).build();
    }

    private ResponseEntity<PhoneBookPage> save(long id, String name, String phone, String email) {
        String error = "";
        if (name.isBlank() || name.length() > 100) error = "Enter a name between 1 and 100 characters.";
        else if (phone.length() > 40 || !phone.matches("[+0-9() .-]+") || !phone.matches(".*[0-9].*")) {
            error = "Enter a phone number using digits, spaces, +, -, or parentheses (up to 40 characters).";
        } else if (email.length() > 160 || (!email.isEmpty() && !email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))) {
            error = "Enter a valid email address, or leave it blank.";
        }
        if (!error.isEmpty()) {
            return ResponseEntity.badRequest().body(page("", new ContactForm(id, name, phone, email, error)));
        }
        if (id == 0) store.add(name, phone, email);
        else if (!store.update(id, name, phone, email)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Contact not found");
        return ResponseEntity.status(HttpStatus.SEE_OTHER).location(URI.create("/contacts")).build();
    }

    private Contact required(long id) {
        Contact contact = store.find(id);
        if (contact == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Contact not found");
        return contact;
    }

    private PhoneBookPage page(String query, ContactForm form) {
        return new PhoneBookPage(store.search(query), store.size(), query, form);
    }
}
