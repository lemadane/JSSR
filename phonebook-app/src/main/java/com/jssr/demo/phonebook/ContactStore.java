package com.jssr.demo.phonebook;

import org.springframework.stereotype.Service;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Service
public class ContactStore {
    private final ConcurrentHashMap<Long, Contact> contacts = new ConcurrentHashMap<>();
    private final AtomicLong ids = new AtomicLong();

    public ContactStore() {
        add("Alex Morgan", "+1 202 555 0101", "alex@example.com");
        add("Sam Rivera", "+1 202 555 0102", "sam@example.com");
    }

    public List<Contact> search(String query) {
        String needle = query.toLowerCase(Locale.ROOT);
        return contacts.values().stream()
                .filter(c -> (c.name() + " " + c.phone() + " " + c.email()).toLowerCase(Locale.ROOT).contains(needle))
                .sorted(Comparator.comparing(Contact::name, String.CASE_INSENSITIVE_ORDER).thenComparingLong(Contact::id))
                .toList();
    }

    public int size() { return contacts.size(); }
    public Contact find(long id) { return contacts.get(id); }
    public Contact add(String name, String phone, String email) {
        Contact contact = new Contact(ids.incrementAndGet(), name, phone, email);
        contacts.put(contact.id(), contact);
        return contact;
    }
    public boolean update(long id, String name, String phone, String email) {
        return contacts.replace(id, new Contact(id, name, phone, email)) != null;
    }
    public boolean delete(long id) { return contacts.remove(id) != null; }
}
