package com.rs.game.content.quests.touristtrap;

import com.rs.engine.dialogue.Conversation;
import com.rs.engine.dialogue.Dialogue;
import com.rs.engine.dialogue.HeadE;
import com.rs.engine.dialogue.Options;
import com.rs.engine.quest.Quest;
import com.rs.game.content.world.doors.Doors;
import com.rs.game.model.entity.npc.NPC;
import com.rs.game.model.entity.player.Player;
import com.rs.lib.game.Item;
import com.rs.lib.game.Tile;
import com.rs.plugin.annotations.PluginEventHandler;
import com.rs.plugin.handlers.NPCClickHandler;
import com.rs.plugin.handlers.ObjectClickHandler;

import static com.rs.game.content.quests.touristtrap.TouristTrap.*;

/**
 * Tourist Trap milestone 2: the guard-house table with the cell door key, the slave outfit swap and the inner mine
 * gates that only let a disguised player through. All text is in our own words.
 */
@PluginEventHandler
public class TouristTrapCamp extends Conversation {
	private static final int SLAVE = 825;
	private static final int CELL_DOOR_KEY = 1840;
	private static final int SLAVE_SHIRT = 1844, SLAVE_ROBE = 1845, SLAVE_BOOTS = 1846;
	private static final int LOCKPICK = 1523;
	private static final int[] DESERT_ROBES = { 1835, 6386 };

	private static int stageOf(Player p) {
		return p.getQuestManager().getStage(Quest.TOURIST_TRAP);
	}

	private static boolean hasDesertRobe(Player p) {
		for (int id : DESERT_ROBES)
			if (p.getInventory().containsItem(id, 1))
				return true;
		return false;
	}

	private static boolean wearingSlaveOutfit(Player p) {
		return p.getEquipment().containsOneItem(SLAVE_ROBE) && p.getEquipment().containsOneItem(SLAVE_SHIRT);
	}

	public TouristTrapCamp(Player player, NPC npc) {
		super(player);
		int stage = stageOf(player);
		if (stage < MERCENARIES || stage >= QUEST_COMPLETE) {
			addPlayer(HeadE.CALM_TALK, "Hello.");
			addNPC(SLAVE, HeadE.SAD, "Please, I must keep working or the guards will notice.");
		} else if (stage >= DISGUISE) {
			addPlayer(HeadE.CALM_TALK, "How are you holding up?");
			addNPC(SLAVE, HeadE.CALM_TALK, "Better, thanks to you. Keep your head down in there.");
		} else if (wearingSlaveOutfit(player)) {
			addPlayer(HeadE.CALM_TALK, "I am already wearing your clothes.");
			addNPC(SLAVE, HeadE.HAPPY_TALKING, "Then you are ready. Walk through the inner gates like you belong.");
			addNext(() -> player.getQuestManager().setStage(Quest.TOURIST_TRAP, DISGUISE));
		} else {
			addPlayer(HeadE.CALM_TALK, "You look like you could use some help.");
			addNPC(SLAVE, HeadE.SAD, "These cuffs bind me to the mine. Without them off I cannot leave this spot.");
			addOptions("What would you like to do?", new Options() {
				@Override
				public void create() {
					option("Try to take off the cuffs.", new Dialogue().addNext(() -> freeSlave(player)));
					option("Leave him be.", new Dialogue()
							.addNPC(SLAVE, HeadE.SAD, "I understand. Good luck."));
				}
			});
		}
		create();
	}

	private static void freeSlave(Player player) {
		boolean picked = player.getInventory().containsItem(LOCKPICK, 1);
		player.sendMessage(picked ? "You work the lockpick into the cuffs and they click open."
				: "You struggle with the cuffs for a while until they finally spring open.");
		player.startConversation(new Dialogue()
				.addNPC(SLAVE, HeadE.HAPPY_TALKING, "Free at last! Let me repay you. Swap clothes with me and the guards will take you for a worker.")
				.addNPC(SLAVE, HeadE.CALM_TALK, "I need your desert robe for it, the white one. Brown robes will not fool anyone.")
				.addNext(() -> swapClothes(player)));
	}

	private static void swapClothes(Player player) {
		if (!hasDesertRobe(player)) {
			player.sendMessage("The slave needs a desert robe from you. Come back with one in your backpack.");
			return;
		}
		if (player.getInventory().getFreeSlots() < 1) {
			player.sendMessage("You need some space in your backpack first.");
			return;
		}
		for (int id : DESERT_ROBES) {
			if (player.getInventory().containsItem(id, 1)) {
				player.getInventory().removeItems(new Item(id, 1));
				break;
			}
		}
		player.getInventory().addItem(SLAVE_ROBE, 1);
		if (player.getInventory().hasFreeSlots())
			player.getInventory().addItem(SLAVE_SHIRT, 1);
		else
			World_dropShirt(player);
		if (player.getInventory().hasFreeSlots())
			player.getInventory().addItem(SLAVE_BOOTS, 1);
		player.sendMessage("The slave hands you his ragged clothes. Put them on to pass the inner gates.");
		player.getQuestManager().setStage(Quest.TOURIST_TRAP, DISGUISE);
	}

	private static void World_dropShirt(Player player) {
		com.rs.game.World.addGroundItem(new Item(SLAVE_SHIRT, 1), Tile.of(player.getTile()), player);
	}

	public static NPCClickHandler handleSlaves = new NPCClickHandler(new Object[] { 825, 826, 1753, 1768, 4985 }, e -> {
		if (e.isAtNPC() && e.getOption().equalsIgnoreCase("talk-to"))
			e.getPlayer().startConversation(new TouristTrapCamp(e.getPlayer(), e.getNPC()));
	});

	public static ObjectClickHandler handleKeyTable = new ObjectClickHandler(new Object[] { 18902 }, new Tile[] { Tile.of(3291, 3034, 0) }, e -> {
		Player player = e.getPlayer();
		if (!e.getOption().equalsIgnoreCase("search"))
			return;
		if (stageOf(player) < MERCENARIES || stageOf(player) >= QUEST_COMPLETE) {
			player.sendMessage("You search the table but find nothing interesting.");
			return;
		}
		if (player.getInventory().containsItem(CELL_DOOR_KEY, 1)) {
			player.sendMessage("You search the table but find nothing else.");
			return;
		}
		if (!player.getInventory().hasFreeSlots()) {
			player.sendMessage("You need some space in your backpack first.");
			return;
		}
		player.getInventory().addItem(CELL_DOOR_KEY, 1);
		player.sendMessage("You search the table and find a cell door key.");
	});

	public static ObjectClickHandler handleMineGates = new ObjectClickHandler(new Object[] { 2675, 2676 }, e -> {
		Player player = e.getPlayer();
		if (stageOf(player) >= MERCENARIES && wearingSlaveOutfit(player)) {
			if (stageOf(player) == MERCENARIES)
				player.getQuestManager().setStage(Quest.TOURIST_TRAP, DISGUISE);
			Doors.handleDoubleDoor(player, e.getObj());
			return;
		}
		player.sendMessage("The guards will not let you through. You would need to look like one of the slaves.");
	});
}
