package com.rs.game.content.world.npcs;

import com.rs.engine.dialogue.Conversation;
import com.rs.engine.dialogue.HeadE;
import com.rs.plugin.annotations.PluginEventHandler;
import com.rs.plugin.handlers.NPCClickHandler;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Small talk with the generic Man and Woman NPCs. This used to be a Kotlin script
 * (plugins/generic-dialogues/man-dialogue.plugin.kts); it is plain Java now so the app does not have to
 * carry the 55 MB Kotlin compiler just to run it.
 */
@PluginEventHandler
public final class TownsfolkDialogue {
    private static final HeadE[] HEADS = {
            HeadE.HAPPY_TALKING, HeadE.CALM_TALK, HeadE.CALM_TALK, HeadE.CONFUSED,
            HeadE.HAPPY_TALKING, HeadE.NERVOUS, HeadE.WORRIED
    };
    private static final String[] TEXT = {
            "I'm fine!",
            "I think we need a new king. The one we've got isn't good.",
            "Not too bad. But I'm quite worried about the goblin population these days.",
            "Who are you?..",
            "Hello.",
            "I've heard there are many fearsome creatures that dwell underground...",
            "I'm a little worried. I've heard there are people killing citizens at random."
    };

    public static NPCClickHandler talkToTownsfolk = new NPCClickHandler(
            new Object[] { "Man", "Woman" }, new String[] { "Talk-to" }, e -> {
        int i = ThreadLocalRandom.current().nextInt(TEXT.length);
        Conversation c = new Conversation(e.getPlayer());
        c.addPlayer(HeadE.HAPPY_TALKING, "Hello, how's it going?").addNPC(e.getNPCId(), HEADS[i], TEXT[i]);
        e.getPlayer().startConversation(c);
    });

    private static final String[] GENERIC = {
            "Hello there, adventurer.",
            "Good to see a friendly face around here.",
            "I'm afraid I don't have much to say right now.",
            "Hmm? Oh, hello. Sorry, my mind was elsewhere.",
            "Can't stop to chat for long, I'm rather busy.",
            "Nice day for it, isn't it?",
            "Keep your wits about you out there.",
            "Hello. Is there something I can help you with?"
    };

    /**
     * Fallback for every NPC that has a Talk-to option but no dialogue of its own anywhere in the server
     * (many quest characters), so clicking them gives a short friendly reply instead of
     * "Nothing interesting happens". NPCs with their own dialogue are matched first and never reach this.
     */
    /** Same reply as the Talk-to fallback below; also used by NPCHandler for NPCs whose click matched no handler. */
    public static void talkGeneric(com.rs.game.model.entity.player.Player player, int npcId) {
        Conversation c = new Conversation(player);
        c.addPlayer(HeadE.HAPPY_TALKING, "Hello.").addNPC(npcId, HeadE.CALM_TALK,
                GENERIC[ThreadLocalRandom.current().nextInt(GENERIC.length)]);
        player.startConversation(c);
    }

    public static NPCClickHandler talkToAnyone = new NPCClickHandler(
            true, new Object[0], new String[] { "Talk-to" }, e -> {
        Conversation c = new Conversation(e.getPlayer());
        c.addPlayer(HeadE.HAPPY_TALKING, "Hello.").addNPC(e.getNPCId(), HeadE.CALM_TALK,
                GENERIC[ThreadLocalRandom.current().nextInt(GENERIC.length)]);
        e.getPlayer().startConversation(c);
    });
}
