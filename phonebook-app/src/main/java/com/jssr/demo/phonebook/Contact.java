package com.jssr.demo.phonebook;

/** Application data, not a rendering component. */
public record Contact(long id, String name, String phone, String email) {}
