package com.example.myapplication;

public class Tactic {
    private String name;
    private String description;
    private String usage;

    public Tactic(String name, String description, String usage) {
        this.name = name;
        this.description = description;
        this.usage = usage;
    }

    public String getName() { return name; }
    public String getDescription() { return description; }
    public String getUsage() { return usage; }
}
