package com.rs.game.content.quests.touristtrap;

import com.rs.engine.quest.Quest;
import com.rs.engine.quest.QuestHandler;
import com.rs.engine.quest.QuestOutline;
import com.rs.game.model.entity.player.Player;
import com.rs.lib.Constants;
import com.rs.plugin.annotations.PluginEventHandler;

import java.util.ArrayList;
import java.util.List;

/**
 * The Tourist Trap. Added for the offline build (scripts/server-patch); the stock server only registers the quest.
 * Milestone 1: starting it with Irena. Later stages have journal text only; their gameplay is not written yet.
 * Dialogue is written in our own words.
 */
@QuestHandler(
		quest = Quest.TOURIST_TRAP,
		startText = "Speak to Irena, near the Shantay Pass south of Al Kharid.",
		itemsText = "Desert shirt, robe and boots, 10 feathers, a bronze bar, a hammer and about 200 coins.",
		combatText = "You will need to defeat the Mercenary Captain (level 15).",
		rewardsText = "2 Quest points<br>4,650 XP in two of Agility, Fletching, Smithing or Thieving<br>The ability to smith darts<br>A wrought iron key",
		completedStage = 11
)
@PluginEventHandler
public class TouristTrap extends QuestOutline {
	public final static int NOT_STARTED = 0;
	public final static int FIND_CLUES = 1;
	public final static int MERCENARIES = 2;
	public final static int DISGUISE = 3;
	public final static int PINEAPPLE = 4;
	public final static int PLANS = 5;
	public final static int DART = 6;
	public final static int MINE = 7;
	public final static int BARREL = 8;
	public final static int ESCAPE = 9;
	public final static int RETURN_TO_IRENA = 10;
	public final static int QUEST_COMPLETE = 11;

	@Override
	public List<String> getJournalLines(Player player, int stage) {
		ArrayList<String> lines = new ArrayList<>();
		switch (stage) {
			case NOT_STARTED -> {
				lines.add("Irena's daughter Ana has vanished somewhere in the desert.");
				lines.add("");
				lines.add("I can start this quest by speaking to Irena near the");
				lines.add("Shantay Pass, south of Al Kharid.");
				lines.add("");
				lines.add("I will need level 10 Fletching and level 20 Smithing,");
				lines.add("and I must be ready to fight a level 15 mercenary.");
			}
			case FIND_CLUES -> {
				lines.add("Irena asked me to find her daughter Ana. She found");
				lines.add("footprints heading south and fears they lead to the");
				lines.add("desert mining camp.");
				lines.add("");
				lines.add("I should follow the footprints south.");
			}
			case MERCENARIES -> {
				lines.add("I beat the Mercenary Captain and took his key. Inside the camp");
				lines.add("I should search the table in the guard house for a cell door key,");
				lines.add("then free a slave and swap clothes with him so the guards at the");
				lines.add("inner mine gates take me for a worker.");
			}
			case DISGUISE -> {
				lines.add("I am inside the camp. If I swap clothes with a slave I");
				lines.add("could pass for one of the workers.");
			}
			case PINEAPPLE -> {
				lines.add("I need a Tenti pineapple from the guard to bargain with the");
				lines.add("Bedabin nomads to the west.");
			}
			case PLANS -> lines.add("Al Shabim wants the technical plans held by Captain Siad.");
			case DART -> {
				lines.add("I must use the Bedabin's anvil to make a prototype dart for");
				lines.add("Al Shabim.");
			}
			case MINE -> lines.add("Dressed as a slave, I must enter the mine and look for Ana.");
			case BARREL -> lines.add("I found Ana. She needs to be smuggled out in a barrel.");
			case ESCAPE -> lines.add("Ana is hidden. I must get the barrel out of the mine.");
			case RETURN_TO_IRENA -> lines.add("Ana is free. I should return her to Irena.");
			case QUEST_COMPLETE -> {
				lines.add("");
				lines.add("");
				lines.add("QUEST COMPLETE!");
			}
			default -> lines.add("Invalid quest stage. Report this to an administrator.");
		}
		return lines;
	}

	@Override
	public void complete(Player player) {
		// The real quest lets you pick two skills; until that choice exists, Smithing and Fletching.
		player.getSkills().addXpQuest(Constants.SMITHING, 4650);
		player.getSkills().addXpQuest(Constants.FLETCHING, 4650);
		player.getVars().setVarBit(2807, 1); // the stock Irena spawn now shows her at home (npc 4988)
		sendQuestCompleteInterface(player, 1540);
	}
}
