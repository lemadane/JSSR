package com.jssr.registrationconflicts;

import com.jssr.core.JssrComponent;

public class DuplicateComponents {
    public static class First {
        public record ConflictingTag() implements JssrComponent {
            public String render() { return "first"; }
        }
    }
    public static class Second {
        public record ConflictingTag() implements JssrComponent {
            public String render() { return "second"; }
        }
    }
}
