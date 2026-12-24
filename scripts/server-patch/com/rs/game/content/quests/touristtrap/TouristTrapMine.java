package com.rs.game.content.quests.touristtrap;

import com.rs.engine.dialogue.Dialogue;
import com.rs.engine.dialogue.HeadE;
import com.rs.engine.dialogue.Options;
import com.rs.engine.quest.Quest;
import com.rs.lib.Constants;
import com.rs.game.World;
import com.rs.game.model.entity.npc.NPC;
import com.rs.game.model.entity.player.Player;
import com.rs.lib.game.Item;
import com.rs.lib.game.Tile;
import com.rs.plugin.annotations.PluginEventHandler;
import com.rs.plugin.handlers.ItemOnItemHandler;
import com.rs.plugin.handlers.ItemOnNPCHandler;
import com.rs.plugin.handlers.ItemOnObjectHandler;
import com.rs.plugin.handlers.NPCClickHandler;
import com.rs.plugin.handlers.ObjectClickHandler;

import static com.rs.game.content.quests.touristtrap.TouristTrap.*;

/**
 * Tourist Trap, the rest of the quest: mine entrance and guard, Al Shabim, Captain Siad's chest, the experimental anvil,
 * the mine cart, Ana's barrel, the winch and the cart ride home. Movement through the mine is done with teleports to
 * tiles measured from the map data. All dialogue is in our own words.
 */
@PluginEventHandler
public class TouristTrapMine {
	private static final int AL_SHABIM = 832, SIAD = 831, GUARD = 4989, ANA = 822, SLAVE = 825;
	private static final int SLAVE_SHIRT = 1844, SLAVE_ROBE = 1845;
	private static final int PINEAPPLE = 1851, PLANS = 1850, BEDABIN_KEY = 1852;
	private static final int DART_TIP = 1853, DART = 1849, EMPTY_BARREL = 1841, ANA_BARREL = 1842;
	private static final int BRONZE_BAR = 2349, FEATHER = 314, SAILING_BOOK = 9904;
	private static final String DISTRACTED = "tt_siad_distracted";

	private static final Tile SURFACE_EXIT = Tile.of(3301, 3034, 0);
	private static final Tile POCKET = Tile.of(3279, 9424, 0);
	private static final Tile LOADING_BAY = Tile.of(3300, 9420, 0);
	private static final Tile SLAVE_SIDE = Tile.of(3318, 9432, 0);
	private static final Tile BAY_SIDE = Tile.of(3303, 9419, 0);
	private static final Tile ANA_TILE = Tile.of(3322, 9450, 0);
	private static final Tile BEFORE_ANA_GATE = Tile.of(3322, 9446, 0);
	private static final Tile CAMP_WINCH = Tile.of(3280, 3019, 0);
	private static final Tile SHANTAY = Tile.of(3304, 3116, 0);

	private static NPC ana;

	private static int stageOf(Player p) {
		return p.getQuestManager().getStage(Quest.TOURIST_TRAP);
	}

	private static void setStage(Player p, int stage) {
		p.getQuestManager().setStage(Quest.TOURIST_TRAP, stage);
	}

	private static boolean inQuest(Player p) {
		int s = stageOf(p);
		return s > NOT_STARTED && s < QUEST_COMPLETE;
	}

	private static boolean slave(Player p) {
		return p.getEquipment().containsOneItem(SLAVE_ROBE) && p.getEquipment().containsOneItem(SLAVE_SHIRT);
	}

	private static boolean has(Player p, int id) {
		return p.getInventory().containsItem(id, 1);
	}

	private static void give(Player p, int id) {
		if (!p.getInventory().addItem(id, 1))
			World.addGroundItem(new Item(id, 1), Tile.of(p.getTile()), p);
	}

	private static void take(Player p, int id) {
		p.getInventory().removeItems(new Item(id, 1));
	}

	// ---------------------------------------------------------------- mine entrance and guard

	public static ObjectClickHandler handleSurfaceMineGate = new ObjectClickHandler(new Object[] { 2675, 2676 }, e -> {
		Player p = e.getPlayer();
		if (!e.getOption().equalsIgnoreCase("open"))
			return;
		if (inQuest(p) && stageOf(p) >= MERCENARIES && slave(p)) {
			if (stageOf(p) == MERCENARIES)
				setStage(p, DISGUISE);
			p.sendMessage("You shuffle through the gate with the other slaves.");
			p.tele(POCKET);
			return;
		}
		p.sendMessage("The guards will not let you through. You would need to look like one of the slaves.");
	});

	public static ObjectClickHandler handleCaveExit = new ObjectClickHandler(new Object[] { 2698, 2699 }, e -> {
		e.getPlayer().sendMessage("You climb out of the mine.");
		e.getPlayer().tele(SURFACE_EXIT);
	});

	public static ObjectClickHandler handleGuardGate = new ObjectClickHandler(new Object[] { 2690, 2691 }, e -> {
		Player p = e.getPlayer();
		int stage = stageOf(p);
		if (p.getY() > 9426) {
			p.tele(POCKET);
			return;
		}
		if (!inQuest(p) || !slave(p)) {
			p.startConversation(new Dialogue().addNPC(GUARD, HeadE.ANGRY, "Slaves only. Get back to work, or get out."));
			return;
		}
		if (stage >= MINE) {
			p.sendMessage("The guard nods at you and waves you through.");
			p.tele(LOADING_BAY);
			return;
		}
		if (stage == DISGUISE || stage == PINEAPPLE) {
			p.startConversation(new Dialogue()
					.addPlayer(HeadE.CALM_TALK, "I would like to get to the other part of the mine.")
					.addNPC(GUARD, HeadE.CALM_TALK, "Nobody goes through for free. Bring me a Tenti pineapple and we can talk.")
					.addPlayer(HeadE.CONFUSED, "Where would I find one of those?")
					.addNPC(GUARD, HeadE.CALM_TALK, "The Bedabin nomads west of here have them. Not my problem how you get one.")
					.addNext(() -> {
						if (stageOf(p) == DISGUISE)
							setStage(p, PINEAPPLE);
					}));
			return;
		}
		// PLANS or DART: still working on the pineapple
		if (has(p, PINEAPPLE)) {
			p.startConversation(new Dialogue()
					.addNPC(GUARD, HeadE.CALM_TALK, "Is that a Tenti pineapple? Hand it over and in you go.")
					.addNext(() -> {
						take(p, PINEAPPLE);
						setStage(p, MINE);
						p.tele(LOADING_BAY);
					}));
		} else {
			p.startConversation(new Dialogue().addNPC(GUARD, HeadE.CALM_TALK, "No pineapple, no passage."));
		}
	});

	// ---------------------------------------------------------------- Al Shabim

	public static NPCClickHandler handleAlShabim = new NPCClickHandler(new Object[] { AL_SHABIM }, e -> {
		if (!e.isAtNPC() || !e.getOption().equalsIgnoreCase("talk-to"))
			return;
		Player p = e.getPlayer();
		int stage = stageOf(p);
		Dialogue d = new Dialogue();
		if (!inQuest(p) || stage < PINEAPPLE) {
			d.addPlayer(HeadE.CALM_TALK, "Hello there.");
			d.addNPC(AL_SHABIM, HeadE.CALM_TALK, "Peace be with you, traveller. Our camp is small but you are welcome.");
		} else if (stage == PINEAPPLE) {
			d.addPlayer(HeadE.CALM_TALK, "The mine guard wants a Tenti pineapple. I hear your people grow them.");
			d.addNPC(AL_SHABIM, HeadE.CALM_TALK, "We do, and I could spare one. But my people want something from the camp where the slaves are kept.");
			d.addNPC(AL_SHABIM, HeadE.CALM_TALK, "Captain Siad keeps the technical plans for a new dart design in a chest. Bring them to me.");
			d.addNPC(AL_SHABIM, HeadE.CALM_TALK, "Take this key. It opens the tent where our experimental anvil stands. You will need it later.");
			d.addNext(() -> {
				if (!has(p, BEDABIN_KEY))
					give(p, BEDABIN_KEY);
				setStage(p, PLANS);
			});
		} else if (stage == PLANS) {
			if (has(p, PLANS)) {
				d.addPlayer(HeadE.HAPPY_TALKING, "I have the plans from Captain Siad.");
				d.addNPC(AL_SHABIM, HeadE.HAPPY_TALKING, "Excellent! Now we can build the prototype. Use bronze bars on our anvil, then fit feathers to the tip, and bring me the dart.");
				d.addNext(() -> {
					take(p, PLANS);
					setStage(p, DART);
				});
			} else {
				d.addPlayer(HeadE.CALM_TALK, "Remind me what you need?");
				d.addNPC(AL_SHABIM, HeadE.CALM_TALK, "The technical plans from Captain Siad's chest in the mining camp.");
			}
		} else if (stage == DART) {
			if (has(p, DART)) {
				d.addPlayer(HeadE.HAPPY_TALKING, "Here is your prototype dart.");
				d.addNPC(AL_SHABIM, HeadE.HAPPY_TALKING, "Beautiful work. Our people owe you. Here is your Tenti pineapple, and some darts for your trouble.");
				d.addNext(() -> {
					take(p, DART);
					give(p, PINEAPPLE);
					p.getInventory().addItem(806, 10);
					setStage(p, MINE);
				});
			} else {
				d.addPlayer(HeadE.CALM_TALK, "How do I make the dart again?");
				d.addNPC(AL_SHABIM, HeadE.CALM_TALK, "Bronze bar on the anvil in our northern tent for the tip. Then add a feather to it.");
			}
		} else {
			d.addPlayer(HeadE.CALM_TALK, "Hello again.");
			d.addNPC(AL_SHABIM, HeadE.CALM_TALK, "Go safely, friend. Our people will remember you.");
		}
		p.startConversation(d);
	});

	// ---------------------------------------------------------------- Captain Siad, bookcase and chest

	public static NPCClickHandler handleSiad = new NPCClickHandler(new Object[] { SIAD }, e -> {
		if (!e.isAtNPC() || !e.getOption().equalsIgnoreCase("talk-to"))
			return;
		Player p = e.getPlayer();
		Dialogue d = new Dialogue();
		if (stageOf(p) == PLANS && !has(p, PLANS)) {
			if (has(p, SAILING_BOOK)) {
				d.addPlayer(HeadE.CALM_TALK, "I found this book about sailing. I thought you might want it.");
				d.addNPC(SIAD, HeadE.HAPPY_TALKING, "Sailing! Where did you find that? I could talk about ships all day. Come here, let me show you a few charts.");
				d.addNext(() -> {
					p.getTempAttribs().setB(DISTRACTED, true);
					p.sendMessage("Captain Siad is absorbed in his charts. Now might be the time to check his chest.");
				});
			} else {
				d.addPlayer(HeadE.CALM_TALK, "Good day, Captain.");
				d.addNPC(SIAD, HeadE.ANGRY, "What do you want? I am busy, and I do not like visitors poking around.");
				d.addNPC(SIAD, HeadE.CALM_TALK, "If you want to talk, talk about something worth my time. Ships, perhaps. I miss the sea.");
			}
		} else {
			d.addPlayer(HeadE.CALM_TALK, "Hello.");
			d.addNPC(SIAD, HeadE.CALM_TALK, "Keep your hands off my things.");
		}
		p.startConversation(d);
	});

	public static ObjectClickHandler handleBookcase = new ObjectClickHandler(new Object[] { 2678 }, new Tile[] { Tile.of(3284, 3032, 1) }, e -> {
		Player p = e.getPlayer();
		if (stageOf(p) == PLANS && !has(p, SAILING_BOOK) && !has(p, PLANS)) {
			give(p, SAILING_BOOK);
			p.sendMessage("You search the bookcase and find a book about sailing.");
		} else
			p.sendMessage("You search the bookcase but find nothing of interest.");
	});

	public static ObjectClickHandler handleChest = new ObjectClickHandler(new Object[] { 2677 }, new Tile[] { Tile.of(3292, 3033, 1) }, e -> {
		Player p = e.getPlayer();
		if (stageOf(p) != PLANS || has(p, PLANS)) {
			p.sendMessage("The chest is locked.");
			return;
		}
		if (!p.getTempAttribs().getB(DISTRACTED)) {
			p.sendMessage("Captain Siad is watching you. You cannot touch his chest while he is paying attention.");
			return;
		}
		p.getTempAttribs().removeB(DISTRACTED);
		give(p, PLANS);
		p.sendMessage("While the captain is distracted you open the chest and take the technical plans.");
	});

	// ---------------------------------------------------------------- experimental anvil

	public static ObjectClickHandler handleAnvil = new ObjectClickHandler(new Object[] { 2672 }, e -> {
		Player p = e.getPlayer();
		if (stageOf(p) != DART) {
			p.sendMessage("You are not sure how to use this strange anvil.");
			return;
		}
		if (!has(p, BEDABIN_KEY)) {
			p.sendMessage("The tent is locked. You need the Bedabin key.");
			return;
		}
		if (!has(p, BRONZE_BAR)) {
			p.sendMessage("You need a bronze bar to forge a dart tip.");
			return;
		}
		take(p, BRONZE_BAR);
		give(p, DART_TIP);
		p.getSkills().addXp(Constants.SMITHING, 12.5);
		p.sendMessage("You forge a prototype dart tip on the strange anvil.");
	});

	public static ItemOnItemHandler handleDartTip = new ItemOnItemHandler(DART_TIP, FEATHER, e -> {
		Player p = e.getPlayer();
		if (stageOf(p) != DART) {
			p.sendMessage("Nothing interesting happens.");
			return;
		}
		take(p, DART_TIP);
		take(p, FEATHER);
		give(p, DART);
		p.getSkills().addXp(Constants.FLETCHING, 10);
		p.sendMessage("You attach a feather to the tip and make a prototype dart.");
	});

	// ---------------------------------------------------------------- barrels, cart, Ana

	public static ObjectClickHandler handleBarrels = new ObjectClickHandler(new Object[] { 2680, 2681 }, e -> {
		Player p = e.getPlayer();
		if (!e.getOption().equalsIgnoreCase("search"))
			return;
		if (stageOf(p) >= MINE && stageOf(p) < ESCAPE && !has(p, EMPTY_BARREL) && !has(p, ANA_BARREL)) {
			give(p, EMPTY_BARREL);
			p.sendMessage("You find an empty barrel and take it.");
		} else
			p.sendMessage("You search the barrel but find nothing useful.");
	});

	private static void ensureAna() {
		if (ana == null || ana.hasFinished())
			ana = World.spawnNPC(ANA, ANA_TILE, true, true);
	}

	public static ObjectClickHandler handleMineCart = new ObjectClickHandler(new Object[] { 2684 }, e -> {
		Player p = e.getPlayer();
		if (!e.getOption().equalsIgnoreCase("search"))
			return;
		if (stageOf(p) < MINE || stageOf(p) >= QUEST_COMPLETE) {
			p.sendMessage("You search the cart but find nothing but rubble.");
			return;
		}
		boolean toSlaves = e.getObj().getTile().getY() < 9425;
		p.sendMessage("You climb into the cart and it rattles along the tracks.");
		if (toSlaves) {
			ensureAna();
			p.tele(SLAVE_SIDE);
		} else
			p.tele(BAY_SIDE);
	});

	public static ObjectClickHandler handleAnaGates = new ObjectClickHandler(new Object[] { 2687, 2688 }, e -> {
		Player p = e.getPlayer();
		if (stageOf(p) < MINE || !slave(p)) {
			p.sendMessage("The gate is locked and watched by guards.");
			return;
		}
		ensureAna();
		p.tele(p.getY() < 9448 ? ANA_TILE : BEFORE_ANA_GATE);
	});

	public static NPCClickHandler handleAna = new NPCClickHandler(new Object[] { 822, 823 }, e -> {
		if (!e.isAtNPC() || !e.getOption().equalsIgnoreCase("talk-to"))
			return;
		Player p = e.getPlayer();
		int stage = stageOf(p);
		Dialogue d = new Dialogue();
		if (stage == MINE) {
			d.addPlayer(HeadE.CALM_TALK, "Ana? Your mother Irena sent me to bring you home.");
			d.addNPC(ANA, HeadE.HAPPY_TALKING, "Mother sent you? I thought nobody would ever come. But the guards watch every gate.");
			d.addOptions("What would you like to say?", new Options() {
				@Override
				public void create() {
					option("I will hide you in a barrel and carry you out.", new Dialogue()
							.addNPC(ANA, HeadE.SCARED, "In a barrel? That is a crazy idea. I will not be shut in a barrel.")
							.addPlayer(HeadE.CALM_TALK, "It is the only way past the guards. I have an empty barrel with me.")
							.addNPC(ANA, HeadE.CALM_TALK, "...All right. Bring the barrel over and I will climb in. Please be quick."));
					option("I will find another way.", new Dialogue()
							.addNPC(ANA, HeadE.SAD, "Please hurry."));
				}
			});
		} else if (stage > MINE && stage < QUEST_COMPLETE) {
			d.addPlayer(HeadE.CALM_TALK, "Stay quiet, we are nearly out.");
			d.addNPC(ANA, HeadE.CALM_TALK, "I trust you.");
		} else {
			d.addPlayer(HeadE.CALM_TALK, "Hello.");
			d.addNPC(ANA, HeadE.CALM_TALK, "Do I know you?");
		}
		p.startConversation(d);
	});

	public static ItemOnNPCHandler handleBarrelOnAna = new ItemOnNPCHandler(new Object[] { 822, 823 }, e -> {
		Player p = e.getPlayer();
		if (e.getItem().getId() != EMPTY_BARREL || stageOf(p) != MINE) {
			p.sendMessage("Nothing interesting happens.");
			return;
		}
		p.startConversation(new Dialogue()
				.addNPC(ANA, HeadE.SCARED, "Here goes. If I suffocate in there, I will never forgive you.")
				.addNext(() -> {
					take(p, EMPTY_BARREL);
					give(p, ANA_BARREL);
					setStage(p, BARREL);
					p.sendMessage("Ana climbs into the barrel and you close the lid.");
				}));
	});

	// ---------------------------------------------------------------- winch and cart ride home

	public static ItemOnObjectHandler handleBarrelOnBucket = new ItemOnObjectHandler(new Object[] { 18951 }, new Object[] { ANA_BARREL }, e -> {
		Player p = e.getPlayer();
		if (stageOf(p) != BARREL) {
			p.sendMessage("Nothing interesting happens.");
			return;
		}
		take(p, ANA_BARREL);
		setStage(p, ESCAPE);
		p.sendMessage("You lash the barrel to the winch bucket. Up in the camp, someone will have to operate the winch.");
		p.tele(BAY_SIDE.transform(-5, 0, 0));
	});

	public static ObjectClickHandler handleWinchBucket = new ObjectClickHandler(new Object[] { 18951 }, e ->
			e.getPlayer().sendMessage("A heavy bucket on a rope. It hauls cargo up to the camp above."));

	public static ObjectClickHandler handleCampWinch = new ObjectClickHandler(new Object[] { 18888 }, e -> {
		Player p = e.getPlayer();
		if (!e.getOption().equalsIgnoreCase("operate"))
			return;
		if (stageOf(p) == ESCAPE && !has(p, ANA_BARREL)) {
			p.sendMessage("You turn the winch. The rope groans and a barrel rises into view beside it.");
		} else
			p.sendMessage("You turn the winch but nothing is attached to the rope.");
	});

	public static ObjectClickHandler handleCampBarrel = new ObjectClickHandler(new Object[] { 18887 }, e -> {
		Player p = e.getPlayer();
		if (stageOf(p) == ESCAPE && !has(p, ANA_BARREL) && e.getObj().getTile().getX() == 3280) {
			give(p, ANA_BARREL);
			p.sendMessage("You open the barrel by the winch and find Ana inside, alive and cross. You close it again and pick it up.");
		} else
			p.sendMessage("Nothing interesting happens.");
	});

	public static ObjectClickHandler handleCartDriverObj = new ObjectClickHandler(new Object[] { 36748 }, e -> {
		Player p = e.getPlayer();
		if (stageOf(p) == ESCAPE && has(p, ANA_BARREL)) {
			take(p, ANA_BARREL);
			setStage(p, RETURN_TO_IRENA);
			p.sendMessage("The cart rolls out of the camp with you and Ana aboard.");
			p.tele(SHANTAY);
		} else
			p.sendMessage("The camel snorts and ignores you.");
	});
}
