package com.example.Matcho.astral;

import java.time.*;
import java.util.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

/** État privé. Seul le serveur choisit les gains, les prix et les dates. */
public class Journey {
    static final List<String> PLACES = List.of("JP","TN","FR","EG","IT","BR","IS","MA","CA","ES","KR","IN");
    static final Map<String,Integer> PRICES = Map.of("tint",30,"shades",50,"hat",80,"bow",120,
        "wave",150,"cape",250,"frame",400,"stars",600,"rare",1200,"legend",3000);
    static final int MAX_XP = 10098;
    public long revision, day = -1, week = -1, arrival, departed = -1;
    public int frame = -1;
    public int xp, today, crystals, visits, sign, mode, weeklyTasks, weeklyQuiz, weeklyCare;
    public String nickname = "", destination = "", equipped = "", intent = "";
    public boolean shareWithFriends, explainSharing;
    public boolean petGestures = true;
    public boolean hatched, hidden, privateLikes, showPet, showBadge;
    public Set<String> done = new LinkedHashSet<>(), explored = new LinkedHashSet<>(),
        weeklyPlaces = new LinkedHashSet<>(), weekly = new LinkedHashSet<>(),
        souvenirs = new LinkedHashSet<>(), owned = new LinkedHashSet<>(), badges = new LinkedHashSet<>();
    public static int level(int xp) {
        int n = 1;
        while (n < 100 && xp >= n * (n + 3)) n++;
        return n;
    }
    public static int grade(LocalDate since, LocalDate now) {
        if (since == null) return 0;
        int tier = 0;
        for (int months : new int[]{1,3,6,12,24,36,60})
            if (!now.isBefore(since.plusMonths(months))) tier++;
        return tier;
    }
    public static int zodiac(LocalDate birth) {
        if (birth == null) return 0;
        int month = birth.getMonthValue();
        int[] starts = {20,19,21,20,21,21,23,23,23,23,22,22};
        return Math.floorMod(month - (birth.getDayOfMonth() >= starts[month-1] ? 3 : 4), 12);
    }

    private void award(String key, int points, int gems) {
        if (!done.add(key)) return;
        int earned = Math.min(points, Math.min(15 - today, MAX_XP - xp));
        today += earned;
        xp += earned;
        crystals += gems;
    }
    private void task(String key, int points, int gems) {
        if (!done.contains(key)) weeklyTasks++;
        award(key,points,gems);
        if (done.containsAll(List.of("care","tour","quiz"))) award("bonus",3,8);
    }
    private void weeklyGoal(String key, boolean ok, int value) {
        if (ok && weekly.add(key)) crystals += value;
    }
    private void achievement(String key, boolean ok, int value) {
        if (ok && badges.add(key)) crystals += value;
    }
    public void visit(long epochDay) {
        if (day >= epochDay) return;
        day = epochDay;
        done.clear();
        explored.clear();
        today = 0;
        long monday = Math.floorDiv(day + 3, 7);
        if (week != monday) {
            week = monday;
            weekly.clear();
            weeklyPlaces.clear();
            weeklyCare = weeklyQuiz = weeklyTasks = 0;
        }
        award("visit",1,0);
        int slot = (visits++ % 30) + 1;
        switch (slot) {
            case 1,2 -> crystals += 5;
            case 3 -> owned.add("tint");
            case 5 -> crystals += 15;
            case 7 -> owned.add("hat");
            case 10 -> crystals += 25;
            case 14 -> owned.add("wave");
            case 20 -> crystals += 50;
            case 25 -> owned.add("stars");
            case 30 -> owned.add("moon");
        }
    }
    static void require(boolean valid) {
        if (!valid) throw new ResponseStatusException(BAD_REQUEST);
    }
    public void apply(String op, String value, long now) {
        switch(op) {
            case "hatch" -> hatched = true;
            case "care" -> {
                require(hatched);
                if (!done.contains("care")) weeklyCare++;
                task("care",1,2);
            }
            case "explore" -> {
                require(PLACES.contains(value));
                explored.add(value);
                weeklyPlaces.add(value);
                if (explored.size() >= 2) task("tour",3,5);
            }
            case "quiz" -> {
                require(PLACES.get((int)(day % PLACES.size())).equals(value));
                if (!done.contains("quiz")) weeklyQuiz++;
                task("quiz",5,10);
            }
            case "puzzle" -> {
                require(PLACES.get((int)((day + 5) % PLACES.size())).equals(value));
                award("exchange",2,0);
            }
            case "exchange" -> award("exchange",2,0);
            case "depart" -> {
                require(destination.isEmpty() && departed != day && PLACES.contains(value));
                destination = value;
                departed = day;
                arrival = now + Duration.ofHours(8).toMillis();
            }
            case "claim" -> {
                require(!destination.isEmpty() && now >= arrival);
                souvenirs.add(destination);
                destination = "";
                arrival = 0;
            }
            case "buy" -> {
                Integer price = PRICES.get(value);
                require(price != null && !owned.contains(value) && crystals >= price);
                crystals -= price;
                owned.add(value);
                equipped = value;
            }
            case "equip" -> { require(value.isEmpty() || owned.contains(value)); equipped = value; }
            case "name" -> {
                require(value.matches("[\\p{L}\\p{M} '-]{0,20}"));
                nickname = value.trim();
            }
            case "sign" -> { require(value.matches("[0-9]|1[01]")); sign = Integer.parseInt(value); }
            case "mode" -> { require(value.matches("[012]")); mode = Integer.parseInt(value); }
            case "visibility" -> { require(value.matches("[01]")); privateLikes = value.equals("0"); }
            case "showBadge" -> { require(value.matches("[01]")); showBadge = value.equals("1"); }
            case "petGestures" -> { require(value.matches("[01]")); petGestures = value.equals("1"); }
            case "shareWithFriends" -> { require(value.matches("[01]")); shareWithFriends = value.equals("1"); explainSharing = false; }
            case "showPet" -> { require(value.matches("[01]")); showPet = value.equals("1"); }
            case "intent" -> {
                require(Set.of("", "Relation sérieuse", "Rencontre", "Amitié", "Découverte culturelle", "Discuter", "Au feeling").contains(value));
                intent = value;
            }
            case "hidden" -> { require(value.matches("[01]")); hidden = value.equals("1"); }
            default -> throw new ResponseStatusException(BAD_REQUEST);
        }
        weeklyGoal("tasks", weeklyTasks >= 10,30);
        weeklyGoal("world", weeklyPlaces.size() >= 5,20);
        weeklyGoal("quiz", weeklyQuiz >= 3,20);
        weeklyGoal("care", weeklyCare >= 4,20);
        weeklyGoal("all", weekly.size() >= 4,50);
        achievement("first", !souvenirs.isEmpty(),10);
        achievement("ten", souvenirs.size() >= 10,50);
        achievement("stylist", owned.size() >= 10,0);
        achievement("hatch", hatched,0);
        achievement("guardian", level(xp) >= 30,0);
    }
}
