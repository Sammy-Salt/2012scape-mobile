package com.rs.game.content.quests.touristtrap;

import com.rs.engine.dialogue.Conversation;
import com.rs.engine.dialogue.Dialogue;
import com.rs.engine.dialogue.HeadE;
import com.rs.engine.dialogue.Options;
import com.rs.engine.quest.Quest;
import com.rs.game.model.entity.player.Player;
import com.rs.plugin.annotations.PluginEventHandler;
import com.rs.plugin.handlers.NPCClickHandler;

import static com.rs.game.content.quests.touristtrap.TouristTrap.*;

@PluginEventHandler
public class IrenaTouristTrapD extends Conversation {
	private static final int IRENA = 835; // 4986/4987 are the stock spawns that turn into 835 / 4988 by varbit 2807

	public IrenaTouristTrapD(Player player) {
		super(player);
		switch (player.getQuestManager().getStage(Quest.TOURIST_TRAP)) {
			case NOT_STARTED -> {
				addNPC(IRENA, HeadE.SAD, "Oh dear, oh dear. Where can she be?");
				addOptions("Start The Tourist Trap?", new Options() {
					@Override
					public void create() {
						option("Yes.", new Dialogue()
								.addPlayer(HeadE.HAPPY_TALKING, "You look upset. Can I help?")
								.addNPC(IRENA, HeadE.SAD, "My daughter Ana went into the desert a few days ago and she has not come back.")
								.addPlayer(HeadE.CALM_TALK, "What was she doing out there?")
								.addNPC(IRENA, HeadE.SAD, "She is a tourist at heart. She wanted to see the sights and I could not talk her out of it.")
								.addPlayer(HeadE.CALM_TALK, "I could look for her, if you like.")
								.addNPC(IRENA, HeadE.HAPPY_TALKING, "Would you? Bless you! I found some footprints a little way to the south. I fear they lead to the desert mining camp.")
								.addNPC(IRENA, HeadE.CALM_TALK, "Ana was wearing a red silk scarf. Look out for it.")
								.addNext(() -> {
									if (!Quest.TOURIST_TRAP.meetsReqs(player, "to start this quest."))
										return;
									player.getQuestManager().setStage(Quest.TOURIST_TRAP, FIND_CLUES);
								})
						);
						option("No.", new Dialogue()
								.addPlayer(HeadE.CALM_TALK, "Sorry, I have things to do.")
								.addNPC(IRENA, HeadE.SAD, "Oh... Well, if you change your mind...")
						);
					}
				});
			}
			case QUEST_COMPLETE -> {
				addPlayer(HeadE.HAPPY_TALKING, "How is Ana?");
				addNPC(IRENA, HeadE.HAPPY_TALKING, "Home safe, thanks to you. I cannot thank you enough.");
			}
			case RETURN_TO_IRENA -> {
				addNPC(IRENA, HeadE.HAPPY_TALKING, "Ana! You are safe! Thank you, thank you!");
				addNext(() -> player.getQuestManager().completeQuest(Quest.TOURIST_TRAP));
			}
			default -> {
				addPlayer(HeadE.CALM_TALK, "Any news of Ana?");
				addNPC(IRENA, HeadE.SAD, "Not yet. Please keep looking. The footprints went south, towards the mining camp.");
			}
		}
		create();
	}

	public static NPCClickHandler handleIrena = new NPCClickHandler(new Object[] { IRENA, 4986, 4987, 4988 }, e -> {
		if (e.isAtNPC() && e.getOption().equalsIgnoreCase("talk-to"))
			e.getPlayer().startConversation(new IrenaTouristTrapD(e.getPlayer()));
	});
}
