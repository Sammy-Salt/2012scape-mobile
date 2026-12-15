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
        c.addPlayer(HeadE.HAPPY_TALKING, "Hello, how's it going?");
        c.addNPC(e.getNPCId(), HEADS[i], TEXT[i]);
        e.getPlayer().startConversation(c);
    });
}
