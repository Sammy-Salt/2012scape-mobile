package com.rs.game.content.world.npcs;

import com.rs.game.model.entity.player.Player;
import com.rs.game.tasks.WorldTasks;
import kotlin.Unit;
import kotlin.jvm.functions.Function1;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Replaces the server's Ollama (local LLM) chat with built-in phrase lists, so the bots can talk with no
 * network, no model and no extra memory. It keeps the same public methods as the class it replaces, so
 * the rest of the server (public/private/clan chat, the bot commands) needs no changes.
 */
public final class SimulatedPlayerOllama {
    public static final SimulatedPlayerOllama INSTANCE = new SimulatedPlayerOllama();

    private SimulatedPlayerOllama() {}

    // ---------------------------------------------------------------- phrases

    private static List<String> L(String... s) {
        return Collections.unmodifiableList(Arrays.asList(s));
    }

    /** Things bots say on their own, whatever they are doing. */
    private static final List<String> GENERAL = L(
            "anyone know a good money maker?", "just got back from the bank", "my inventory is always full",
            "what level are you guys?", "lag again...", "so close to the next level", "need more coins",
            "anyone selling food?", "this is taking forever", "grinding never ends", "should have banked sooner",
            "what a day", "back in a sec", "anyone want to trade?", "does anyone have a spare knife?",
            "i keep losing my stuff", "nice weather today", "i'm so bored", "just one more level and i'm done",
            "has anyone tried the new content?", "i need a better weapon", "where do i get cheap runes?",
            "walking everywhere is slow", "my legs hurt irl", "brb snack", "anyone got a tip for fast xp?",
            "i forgot my tinderbox again", "what's the best food for the price?", "bank space is a nightmare",
            "who's up for a quest?", "i love this game", "hello everyone", "hi all", "hey guys",
            "good luck everyone", "gl hf", "any clans recruiting?", "is anyone doing slayer?",
            "slayer tasks are so random", "i need to train defence", "my combat level is too low",
            "i should get some better armour", "does anyone have a spare pickaxe?", "how much is that worth?",
            "ge prices are crazy today", "i'd kill for a rare drop", "never getting that drop",
            "so many people here today", "it's quiet today", "is it just me or is it laggy?",
            "i wish i had more bank space", "i need to sell this stuff", "time to restock",
            "anyone know where to find a good fishing spot?", "just finished a quest, finally",
            "quest points are hard to come by", "do i need level 60 for that?", "what's the best way to train strength?",
            "i love this music", "i wonder what they'll add next", "that was close", "oof", "lol", "haha nice",
            "ah well", "off to the bank again", "my feet are tired", "need to eat something",
            "it's a long way to walk", "i can't decide what to train", "does anyone use the ge?",
            "i think i'm lost", "which way is varrock?", "anyone got the time?", "good game",
            "that was fun", "back to work", "one more trip", "just one more", "who wants to duel?",
            "my fingers hurt from clicking", "so many clues, so little time", "treasure trails are fun",
            "i'm saving up for a whip", "i'm saving up for new armour", "need 99 something so bad",
            "grats to anyone who just levelled", "anyone else here for the skilling?", "this world is nice and quiet",
            "good afternoon", "good morning all", "good evening", "see you around", "anyone got spare food?",
            "just dropped my lunch", "found a weird item earlier", "never trust a random trade",
            "stay safe out there", "careful where you walk", "got any tips for a noob?", "new here, what should i do first?",
            "is this world full?", "how's everyone doing?", "what are you all up to?", "need a break soon");

    private static final List<String> FISH = L(
            "fishing is so relaxing", "come on, bite!", "another shrimp...", "lobsters are expensive these days",
            "need more bait", "fishing xp is slow", "got a nice haul of fish", "this spot keeps moving",
            "anyone have a spare harpoon?", "sharks sell well", "my net is full", "nothing's biting",
            "fishing level 99 soon", "that's a big one", "mmm, fresh fish", "needs more cooking afterwards");
    private static final List<String> MINE = L(
            "so many rocks, so little ore", "mining is slow xp", "my pickaxe is ancient", "finally got some coal",
            "anyone know where the good rocks are?", "iron ore again...", "gem drop!", "need a better pickaxe",
            "clink clink clink", "the rocks never end", "got a clay, lol", "mining level 99 someday",
            "runite rocks are always taken", "coal is worth a lot lately", "smelting time", "my arms are sore");
    private static final List<String> WOOD = L(
            "chop chop chop", "found a bird's nest!", "oak logs are cheap now", "need a bigger axe",
            "yews take forever", "magic trees are worth it", "this tree is huge", "woodcutting is so peaceful",
            "got a lot of logs", "burn them or sell them?", "another log in the bank", "timber!",
            "this axe is getting dull", "willows are crowded", "good spot for logs here", "who needs a fletcher?");
    private static final List<String> COMBAT = L(
            "watch out for the big ones", "need to eat", "that hurt", "almost died there",
            "got a good drop!", "anyone want to fight?", "i should bring better food", "prayer helps a ton",
            "so many monsters here", "kill count is going up", "that boss is brutal", "my armour is damaged",
            "need more potions", "good fight", "i keep getting poisoned", "lost my special attack energy",
            "anyone got an antifire?", "taking a quick break from fighting", "that drop was rubbish", "run!");
    private static final List<String> PK = L(
            "pkers around, be careful", "anyone seen a white dot?", "bank your valuables first", "don't skull for no reason",
            "stay out of multi", "watch your back out here", "protect item is a must", "can't escape that one",
            "who's brave enough to fight?", "run, run!", "this is risky", "i should've left my gear at home",
            "tele blocked! ugh", "good fight, gf", "nice hit", "oof that hurt", "wilderness is quiet",
            "anyone want a 1v1?", "my food ran out", "need to teleport out", "that was a lucky hit");
    private static final List<String> MARKET = L(
            "anyone selling dragon bones?", "price check on this?", "ge prices are wild today", "still waiting on my offer",
            "buying cheap, selling high", "who sells noted food?", "i bought too early", "flipping is hard work",
            "the ge is so busy", "anyone got coins to spare?", "need to sell this", "what's the price of nature runes?",
            "my buy offer never completes", "lowballing is a gamble", "buy limits are annoying");
    private static final List<String> SKILL = L(
            "training some skills", "just got a level up!", "xp rates are good", "slow and steady",
            "this skill is such a grind", "good xp per hour here", "need one more level", "bonus xp would be nice",
            "skillcapes are so cool", "the grind is real", "learning as i go", "level 99 is the dream",
            "anyone got a guide for this?", "tips for faster levels?", "it's relaxing, honestly");
    private static final List<String> DUNG = L(
            "anyone up for dungeoneering?", "need one more for a floor", "what complexity are we doing?",
            "i forgot to bind my weapon", "large floor after this?", "this floor is huge", "found a good ring",
            "token count is getting high", "daemonheim is spooky", "anyone want to team up?",
            "my smithing is useful down there", "so many rooms", "watch out for the boss", "party up?");

    /** Replies when a player talks to a bot, by what they said. */
    private static final List<String> HELLO = L(
            "hey!", "hi there", "hello", "hey, what's up?", "hi, how's it going?", "yo", "hello friend",
            "hiya", "o/", "hey there", "hi!", "well hello", "hey, nice to see you", "greetings");
    private static final List<String> HOW = L(
            "i'm good, you?", "not bad, just training", "pretty good thanks", "can't complain", "doing alright, you?",
            "bit bored honestly", "all good here", "fine, just grinding", "great actually, got a level", "tired but ok");
    private static final List<String> THANKS = L(
            "no problem", "np", "anytime", "you're welcome", "happy to help", "no worries", "all good", "don't mention it");
    private static final List<String> TRADE = L(
            "sorry, not trading right now", "nah, i'm good", "i'm busy right now", "maybe later", "not today, sorry",
            "i don't have anything to trade", "can't right now, sorry", "i'll pass, thanks");
    private static final List<String> HELP = L(
            "sorry, i'm new too", "try asking in the clan chat", "i'm not sure, sorry", "check the wiki maybe?",
            "i wish i knew", "hm, not sure about that", "ask someone higher level", "good question, no idea");
    private static final List<String> QUESTION = L(
            "not sure honestly", "hm, good question", "i think so", "probably", "i don't think so", "no idea, sorry",
            "maybe?", "could be", "i wondered that too", "what do you think?", "depends who you ask", "yeah i think so");
    private static final List<String> LAUGH = L(
            "lol", "haha", "lmao", "that's funny", "xd", "hehe", "classic", "haha nice one");
    private static final List<String> BYE = L(
            "see you!", "cya", "bye!", "take care", "later!", "good luck out there", "see ya around", "gtg too, bye");
    private static final List<String> GENERIC = L(
            "yeah", "true", "fair enough", "agreed", "right?", "i hear you", "ha, maybe", "interesting", "oh nice",
            "makes sense", "same here", "ok", "cool", "for sure", "i guess so", "ah i see", "sounds good", "really?",
            "lol ok", "oh yeah?", "hm", "nice one", "ha, true");

    // ------------------------------------------------------------------ logic

    private final java.util.Map<String, String> lastLine = new java.util.concurrent.ConcurrentHashMap<>();

    private String pick(String botKey, List<String> pool) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        String line = pool.get(r.nextInt(pool.size()));
        String prev = lastLine.get(botKey);
        if (line.equals(prev) && pool.size() > 1) line = pool.get(r.nextInt(pool.size()));
        lastLine.put(botKey, line);
        if (lastLine.size() > 2000) lastLine.clear();
        return line;
    }

    private static boolean has(String text, String... words) {
        for (String w : words) if (text.contains(w)) return true;
        return false;
    }

    private List<String> poolForAmbient(String status) {
        String s = status.toLowerCase(Locale.ROOT);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        List<String> specific = null;
        if (has(s, "fish", "angl")) specific = FISH;
        else if (has(s, "mining", " mine", "ore ")) specific = MINE;
        else if (has(s, "woodcut", "chop", "logs")) specific = WOOD;
        else if (has(s, "dungeon", "daemonheim")) specific = DUNG;
        else if (has(s, "wilderness", "pk", "pvp")) specific = PK;
        else if (has(s, "combat", "fight", "slay", "kill")) specific = COMBAT;
        else if (has(s, "grand exchange", " ge ", "trade", "market", "offer")) specific = MARKET;
        else if (has(s, "train", "skill", "xp")) specific = SKILL;
        // Mostly the activity's own phrases, sometimes general chatter.
        if (specific != null && r.nextInt(100) < 70) return specific;
        return GENERAL;
    }

    private List<String> poolForReply(String channel, String message) {
        String m = message == null ? "" : message.toLowerCase(Locale.ROOT).trim();
        if (m.isEmpty()) return GENERIC;
        if (has(m, "thank", "thx", " ty", "ty ", "cheers")) return THANKS;
        if (has(m, "bye", "cya", "gtg", "see you", "see ya", "later")) return BYE;
        if (has(m, "trade", "swap", "buy", "sell", "give me", "lend", "spare coins", "free")) return TRADE;
        if (has(m, "how are", "how r", "hows it", "how's it", "how you", "wbu", "hru", "sup", "what's up", "whats up")) return HOW;
        if (m.startsWith("hi") || m.startsWith("hey") || m.startsWith("hello") || m.startsWith("yo") || has(m, "howdy", "hiya", "greetings", "good morning", "good evening")) return HELLO;
        if (has(m, "lol", "lmao", "haha", "rofl", "xd")) return LAUGH;
        if (has(m, "help", "how do i", "how to", "where do i", "where can i", "where is", "what is", "quest")) return HELP;
        if (m.endsWith("?")) return QUESTION;
        return GENERIC;
    }

    private static void speakLater(final Function1<? super String, Unit> deliver, final String line) {
        int ticks = 2 + ThreadLocalRandom.current().nextInt(4); // a short, human-ish pause
        try {
            WorldTasks.delay(ticks, () -> deliver.invoke(line));
        } catch (Throwable t) {
            deliver.invoke(line);
        }
    }

    // ---------------------------------------------- API used by the server

    public final void configure() {
        // nothing to set up: no model, no network
    }

    public final void reply(SimulatedPlayerBot bot, Player player, String channel, String message,
                            Function1<? super String, Unit> deliver) {
        String key = bot.getUsername();
        List<String> pool = "ambient".equals(channel) ? poolForAmbient(message) : poolForReply(channel, message);
        speakLater(deliver, pick(key, pool));
    }

    public final int forget(Player player) { return 0; }

    public final String activeModel() { return "built-in phrases"; }

    public final void sendModelHelp(Player player) {
        player.sendMessage("Bots talk using built-in phrase lists. There is no language model to choose.");
    }

    public final void selectModel(Player player, String model) { sendModelHelp(player); }

    public final void resetModel(Player player) { sendModelHelp(player); }

    public final List<String> statusLines() {
        List<String> lines = new ArrayList<>();
        lines.add("Bot chat: built-in phrase lists (no language model).");
        return lines;
    }

    public final void sendStatus(Player player) {
        for (String l : statusLines()) player.sendMessage(l);
    }

    public static final void sendStartupStatus(Player player) {
        // intentionally silent
    }
}
