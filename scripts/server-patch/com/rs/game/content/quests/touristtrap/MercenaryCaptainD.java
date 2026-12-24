package com.rs.game.content.quests.touristtrap;

import com.rs.engine.dialogue.Conversation;
import com.rs.engine.dialogue.Dialogue;
import com.rs.engine.dialogue.HeadE;
import com.rs.engine.dialogue.Options;
import com.rs.engine.quest.Quest;
import com.rs.game.World;
import com.rs.game.model.entity.npc.NPC;
import com.rs.game.model.entity.player.Player;
import com.rs.lib.game.Item;
import com.rs.lib.game.Tile;
import com.rs.plugin.annotations.PluginEventHandler;
import com.rs.plugin.handlers.NPCClickHandler;
import com.rs.plugin.handlers.NPCDeathHandler;

import static com.rs.game.content.quests.touristtrap.TouristTrap.*;

/**
 * The Mercenary Captain at the desert mining camp gate. Talking to him during the quest and provoking him starts a
 * fight; the player who wins gets the metal key and the quest moves on (stage MERCENARIES).
 * Dialogue is in our own words.
 */
@PluginEventHandler
public class MercenaryCaptainD extends Conversation {
	private static final int CAPTAIN = 830;
	private static final int METAL_KEY = 1839;
	private static final String PROVOKED = "tt_captain_provoked";

	public MercenaryCaptainD(Player player, NPC npc) {
		super(player);
		int stage = player.getQuestManager().getStage(Quest.TOURIST_TRAP);
		if (stage == FIND_CLUES) {
			addPlayer(HeadE.CALM_TALK, "Hello there. I am looking for a girl who came this way.");
			addNPC(CAPTAIN, HeadE.ANGRY, "Nobody comes through this gate unless I say so. Be on your way.");
			addOptions("What would you like to say?", new Options() {
				@Override
				public void create() {
					option("You must be a very important man to guard such a place.", new Dialogue()
							.addNPC(CAPTAIN, HeadE.CALM_TALK, "I am. The camp is run to my orders. Perhaps you could do a small favour for me.")
							.addNPC(CAPTAIN, HeadE.CALM_TALK, "A rebel named Al Zaba Bhasim is making trouble. Go and kill him for me.")
							.addOptions("What would you like to say?", new Options() {
								@Override
								public void create() {
									option("Yes, I will take care of him.", new Dialogue()
											.addNPC(CAPTAIN, HeadE.CALM_TALK, "Splendid. Come back when it is done."));
									option("I do not kill for strangers.", new Dialogue()
											.addNPC(CAPTAIN, HeadE.ANGRY, "Then you are no use to me. Get out of here.")
											.addOptions("What would you like to say?", new Options() {
												@Override
												public void create() {
													option("Why not do your own dirty work? Are you afraid?", new Dialogue()
															.addNPC(CAPTAIN, HeadE.ANGRY, "Afraid? I will teach you some respect!")
															.addNext(() -> provoke(player, npc)));
													option("Fine. I am leaving.", new Dialogue()
															.addNPC(CAPTAIN, HeadE.CALM_TALK, "Good."));
												}
											}));
								}
							}));
					option("I will just go, then.", new Dialogue()
							.addNPC(CAPTAIN, HeadE.CALM_TALK, "Good.")
					);
				}
			});
		} else if (stage > FIND_CLUES && stage < QUEST_COMPLETE) {
			addPlayer(HeadE.CALM_TALK, "Hello again.");
			addNPC(CAPTAIN, HeadE.CALM_TALK, "You again. Mind your step in the camp.");
		} else {
			addPlayer(HeadE.CALM_TALK, "Hello.");
			addNPC(CAPTAIN, HeadE.CALM_TALK, "What do you want? I am busy.");
		}
		create();
	}

	private static void provoke(Player player, NPC npc) {
		player.getTempAttribs().setB(PROVOKED, true);
		npc.setCombatTarget(player);
	}

	public static NPCClickHandler handleCaptain = new NPCClickHandler(new Object[] { CAPTAIN }, e -> {
		if (e.isAtNPC() && e.getOption().equalsIgnoreCase("talk-to"))
			e.getPlayer().startConversation(new MercenaryCaptainD(e.getPlayer(), e.getNPC()));
	});

	public static NPCDeathHandler handleCaptainDeath = new NPCDeathHandler(CAPTAIN, e -> {
		if (!e.killedByPlayer())
			return;
		Player player = (Player) e.getKiller();
		if (player.getQuestManager().getStage(Quest.TOURIST_TRAP) != FIND_CLUES || !player.getTempAttribs().getB(PROVOKED))
			return;
		player.getTempAttribs().removeB(PROVOKED);
		World.addGroundItem(new Item(METAL_KEY, 1), Tile.of(e.getNPC().getTile()), player);
		player.getQuestManager().setStage(Quest.TOURIST_TRAP, MERCENARIES);
		player.sendMessage("The captain falls and drops a metal key.");
	});
}
