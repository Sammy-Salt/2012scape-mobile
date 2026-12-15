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
            "what level are you guys?", "lag again...", "so close to the next level",
            "need more coins", "anyone selling food?", "this is taking forever",
            "grinding never ends", "should have banked sooner", "what a day",
            "back in a sec", "anyone want to trade?", "does anyone have a spare knife?",
            "i keep losing my stuff", "nice weather today", "i'm so bored",
            "just one more level and i'm done", "has anyone tried the new content?", "i need a better weapon",
            "where do i get cheap runes?", "walking everywhere is slow", "my legs hurt irl",
            "brb snack", "anyone got a tip for fast xp?", "i forgot my tinderbox again",
            "what's the best food for the price?", "bank space is a nightmare", "who's up for a quest?",
            "i love this game", "hello everyone", "hi all",
            "hey guys", "good luck everyone", "gl hf",
            "any clans recruiting?", "is anyone doing slayer?", "slayer tasks are so random",
            "i need to train defence", "my combat level is too low", "i should get some better armour",
            "does anyone have a spare pickaxe?", "how much is that worth?", "ge prices are crazy today",
            "i'd kill for a rare drop", "never getting that drop", "so many people here today",
            "it's quiet today", "is it just me or is it laggy?", "i wish i had more bank space",
            "i need to sell this stuff", "time to restock", "anyone know where to find a good fishing spot?",
            "just finished a quest, finally", "quest points are hard to come by", "do i need level 60 for that?",
            "what's the best way to train strength?", "i love this music", "i wonder what they'll add next",
            "that was close", "oof", "lol",
            "haha nice", "ah well", "off to the bank again",
            "my feet are tired", "need to eat something", "it's a long way to walk",
            "i can't decide what to train", "does anyone use the ge?", "i think i'm lost",
            "which way is varrock?", "anyone got the time?", "good game",
            "that was fun", "back to work", "one more trip",
            "just one more", "who wants to duel?", "my fingers hurt from clicking",
            "so many clues, so little time", "treasure trails are fun", "i'm saving up for a whip",
            "i'm saving up for new armour", "need 99 something so bad", "grats to anyone who just levelled",
            "anyone else here for the skilling?", "this world is nice and quiet", "good afternoon",
            "good morning all", "good evening", "see you around",
            "anyone got spare food?", "just dropped my lunch", "found a weird item earlier",
            "never trust a random trade", "stay safe out there", "careful where you walk",
            "got any tips for a noob?", "new here, what should i do first?", "is this world full?",
            "how's everyone doing?", "what are you all up to?", "need a break soon",
            "spent longer organising my bank than actually playing", "my character has walked halfway across the kingdom today", "that teleport saved me a ridiculous amount of time",
            "i always forget something when i leave the bank", "there goes another perfectly good set of food", "i should probably stop picking up every little thing",
            "inventory management is the real endgame", "finally found a quiet corner of the world", "this place brings back some memories",
            "i remember when this area felt enormous", "the music in this area is still brilliant", "i could listen to this soundtrack all day",
            "the world feels busier than usual today", "everyone seems to be on a different mission", "that was a much longer walk than i remembered",
            "i took the scenic route by accident", "there is always something distracting me in this game", "logged in for a quick trip and lost an hour",
            "time moves strangely when you're grinding", "i've been standing here sorting my gear for ages", "my bank is full of things i'll probably never use",
            "i keep saving items because they might be useful someday", "the number of half-finished plans i have is embarrassing", "today's plan has already gone completely off track",
            "at least the scenery is nice while i waste time", "i really need to remember to bring a spade next time", "forgot my teleport runes again, naturally",
            "nothing like arriving somewhere without the one item you need", "i packed everything except the thing i came here for", "that bank trip turned into a whole expedition",
            "my bank tabs are held together by optimism", "i'm beginning to suspect my character enjoys walking", "the real boss is keeping my inventory organised",
            "i have a talent for choosing the slowest possible route", "another day, another questionable financial decision", "my sense of direction has left the chat",
            "i'd be unstoppable if i remembered what i was doing", "i came here with a plan. the plan is gone now", "my character deserves a holiday after this",
            "i'm powered entirely by cheap food and stubbornness", "that sounded easier when i said it out loud", "i have made several mistakes and learned absolutely nothing",
            "the confidence was there. the preparation was not", "i'm sure past me had a reason for keeping this", "future me can deal with this inventory problem",
            "i keep clicking things like i know what i'm doing", "somehow i've made a simple task complicated", "my greatest enemy remains my own attention span",
            "i should not be allowed near a shop with coins", "i'm collecting problems faster than experience", "that was not part of the plan, but alright",
            "well, that could have gone considerably worse", "i've made peace with being slightly inefficient", "professional time waster reporting for duty",
            "i'm taking the scenic route to absolutely nowhere", "my character's daily steps must be impressive", "i'd call that a successful failure",
            "the strategy is mostly improvisation at this point", "i have no idea how i ended up over here", "another brilliant idea from the department of bad ideas",
            "old varrock still feels like home", "falador has always been one of my favourite places", "lumbridge is where every adventure seems to begin",
            "i still get nostalgic walking through draynor", "the first time i saw karamja i thought it was miles away", "some of these quest characters are unforgettable",
            "i had completely forgotten about this little area", "there are places in this game i never get tired of visiting", "the old quest dialogue still makes me laugh",
            "i miss discovering things without looking them up", "half the fun was figuring things out the hard way", "i remember being excited over my first decent weapon",
            "getting lost used to be part of the adventure", "this game has a strange way of keeping you coming back", "there's a lot more to this world than i remembered",
            "some of the older areas have a lot of character", "i should revisit a few quests i haven't thought about in years", "the little details in this world are easy to overlook",
            "i used to think getting to level 40 was a huge achievement", "funny how familiar everything feels after a long break", "finally making a dent in that long list of goals",
            "one small upgrade at a time", "my next milestone is closer than it looks", "slow progress is still progress",
            "i'm trying to finish what i started for once", "a few more levels should open up some options", "today is mostly about getting the basics sorted",
            "i've got a few goals lined up for this week", "working towards something useful for a change", "i'm putting the expensive upgrades on hold",
            "saving up is easier when i stop impulse buying", "the next unlock should make this much smoother", "i'm slowly getting my account where i want it",
            "not a huge gain today, but i'll take it", "every little bit of progress adds up eventually", "i'm trying to be a bit more organised with my goals",
            "the long-term plan is finally starting to make sense", "i've got a few levels to sort out before that quest", "one day i'll get around to finishing every quest",
            "i'm keeping the goals realistic today", "the road between here and varrock is busier than usual", "draynor always has a slightly gloomy atmosphere",
            "the view from this hill is better than i expected", "it's surprisingly peaceful out here", "this town has more going on than it first appears",
            "i always forget how far north this place is", "the desert is not somewhere i want to wander unprepared", "the music changes the whole feel of an area",
            "i could use a trip somewhere warmer than this", "the docks are a good place to watch the world go by", "i've passed this building a hundred times and never noticed it",
            "some of these paths are ridiculously winding", "the countryside looks peaceful until something attacks you", "i took a wrong turn and found somewhere interesting",
            "this area is full of little corners i'd never explored", "the towns feel different depending on the time of day", "i always end up passing through varrock eventually",
            "there's something oddly comforting about the lumbridge courtyard", "i should spend more time exploring instead of rushing everywhere", "the world feels bigger when you travel without teleporting",
            "good to see a few familiar faces around", "quiet company is still good company", "always nice seeing people helping each other out",
            "someone nearby is having a very productive day", "the chat has been lively today", "it's nice when a world isn't completely packed",
            "a little conversation makes the grind less dull", "everyone seems to have their own routine here", "good luck to anyone chasing a big goal today",
            "congratulations to whoever just got that level", "that was a generous thing to do", "always appreciate a bit of friendly advice",
            "some helpful people around this world", "i've seen some impressive gear walking past today", "someone is having better luck than i am",
            "it's been a friendly crowd today", "hope everyone's having a decent session", "a bit of company makes a long task easier",
            "nice seeing people still enjoying the older content", "there's always something happening if you pay attention", "prices seem to change every time i check",
            "i bought that just before the price dropped, typical", "holding onto this until i decide what to do with it", "that upgrade cost more than i planned",
            "i should have checked the price before buying", "the cost of supplies adds up surprisingly quickly", "finally cleared a few things out of my bank",
            "i've got far too many odds and ends to sell", "some items are worth keeping just for convenience", "i'm trying not to spend every coin i make",
            "that was a much better deal than i expected", "i keep finding uses for things i nearly sold", "the shop prices never seem particularly generous",
            "i'm keeping a little cash aside for emergencies", "my coin pouch has seen better days", "my luck seems to come and go in waves",
            "the drop table has a sense of humour", "that little surprise made the trip worthwhile", "i'll take a useful drop over nothing any day",
            "some trips are better than others", "not every run needs to be spectacular", "i'm still waiting for one of those lucky moments",
            "that reward was worth the effort", "i should probably restock before heading out again", "i've learned not to celebrate too early",
            "the close calls are what make it interesting", "i got away with that one by pure luck", "a quiet trip is sometimes the best kind",
            "i'm getting better at knowing when to leave", "that was a useful reminder to watch my health", "i've got a quest journal full of unfinished business",
            "some quest requirements take more planning than the quest", "i enjoy the quests with a bit of mystery to them", "the dialogue in this game has some brilliant moments",
            "i should read the quest journal before wandering off", "there's probably a clue in the bit of dialogue i skipped", "i always underestimate how much preparation a quest needs",
            "a good quest makes a change from training all day", "i've been putting off that quest for far too long", "the lore around here is more interesting than people think",
            "i like activities that give me a reason to explore", "some of the minigames deserve more attention", "i keep meaning to try something outside my usual routine",
            "a change of activity was long overdue", "today's adventure has taken an unexpected turn", "i should stretch my hands before another long session",
            "taking a moment to enjoy the music", "just settling in for a relaxed session", "i'll call it a day after this next little task",
            "that quick break turned into a proper lunch", "back at it after a bit of fresh air", "i've lost track of how many trips i've made",
            "this is a good place to pause for a moment", "a slower pace sounds good today", "i'm not in a rush to get anywhere",
            "sometimes it's nice to play without chasing xp", "today feels like a good day to take it easy", "i've been playing longer than i meant to",
            "one last thing before i log off", "i'll be around for a little while yet", "time for a short break from the screen",
            "i'm going to stretch my legs and grab a drink", "back sooner than expected", "that was a productive little session",
            "calling that enough progress for one day", "i've always preferred exploring to standing in one spot", "there's something satisfying about a well-planned trip",
            "i'd rather make steady progress than rush everything", "some of the simplest activities are the most relaxing", "i like having a few different goals on the go",
            "the best upgrades are the ones that save time", "i never get tired of a good-looking skillcape", "fashion is important, even when the stats aren't",
            "a tidy bank makes the whole game feel better", "i prefer a quiet world when i'm trying to concentrate", "i enjoy the little side activities as much as the big goals",
            "there's no point rushing if you're not enjoying it", "i like finding my own way around instead of following a guide", "a bit of variety keeps the game interesting",
            "the best sessions are usually the ones without a strict plan", "well, that was unexpected", "oh, that's handy",
            "didn't see that coming", "fairly pleased with how that went", "can't say i planned that very well",
            "that's one way to spend an afternoon", "not the result i was hoping for", "i'll count that as a win",
            "could have been worse, honestly", "that worked out rather nicely", "right, back to the usual routine",
            "well then, onward we go", "that caught me completely off guard", "i'll remember that for next time",
            "a little luck goes a long way", "not bad at all", "that's enough excitement for me",
            "i can live with that result", "a surprisingly decent bit of luck there", "things are finally coming together",
            "the amount of stuff in this game is ridiculous", "there's always another item to collect", "i'm convinced my bank is a museum at this point",
            "i've got supplies for about six different adventures", "my equipment setup changes every five minutes", "i should make a proper list before my next trip",
            "i keep discovering things i didn't know existed", "there are still corners of the map i haven't visited", "i've somehow ended up carrying half a general store",
            "the little conveniences make a big difference", "i'm trying to travel a bit lighter today", "i really ought to use some of these stored supplies",
            "the world is full of distractions in the best way", "i've got a habit of taking the long way around", "there's always one more thing to take care of",
            "i started with one task and ended up doing five", "my plans have a habit of changing halfway through", "i'm making this up as i go along",
            "it's the little victories that keep things moving", "another ordinary day in gielinor", "i have a suspicious number of empty vials in my bank",
            "the nearest shortcut is never as near as i remember", "i've changed my outfit three times without leaving the bank", "there's probably a much easier way to do this",
            "i'm trying to make better use of the items i've collected", "the map makes this look closer than it really is", "i always underestimate how many supplies a trip needs",
            "my usual route has become a bit of a habit", "i've wandered into plenty of trouble by being curious", "some days the simplest plan is the best one",
            "i should stop putting off all the little errands", "i'm getting quite good at making detours", "the bank is basically my second home now",
            "i've got a collection of unfinished business across the map", "a familiar tune came on and i stopped for a moment", "i forgot how much i enjoy just wandering around",
            "the best discoveries happen when i'm not looking for them", "i've been meaning to tidy up my equipment presets", "there's no shortage of things to get distracted by",
            "i'll probably change my mind about the plan again", "i've got enough random loot to open a small shop", "the little details make this world feel lived in",
            "i'm taking a break from being sensible with my time", "that was a surprisingly satisfying bit of progress", "i've spent more time preparing than doing the actual task",
            "the right teleport makes all the difference", "i'm trying to get better at travelling light", "i should visit the places i usually just pass through",
            "my character has had a very busy day doing very little", "i'm enjoying the slower pace for once", "there's always a reason to make one more bank trip",
            "i've got a few spare minutes before the next adventure", "i keep finding old gear i forgot i owned", "somehow the small tasks take up the whole evening",
            "i'm glad i didn't rush through that area", "the world feels different when you stop to look around", "i've made a decent start, even if the plan changed",
            "i'll leave the complicated stuff for another day", "a little wandering never hurt anyone", "i came back for one item and left with a full inventory");

    private static final List<String> FISH = L(
            "fishing is so relaxing", "come on, bite!", "another shrimp...",
            "lobsters are expensive these days", "need more bait", "fishing xp is slow",
            "got a nice haul of fish", "this spot keeps moving", "anyone have a spare harpoon?",
            "sharks sell well", "my net is full", "nothing's biting",
            "fishing level 99 soon", "that's a big one", "mmm, fresh fish",
            "needs more cooking afterwards", "the river looks calm today", "another cast, another chance",
            "i'm running low on feathers", "these fish are stacking up nicely", "the fishing spots have shifted again",
            "wish i had brought a bigger net", "barbarian fishing is a workout", "i should cook these before they spoil",
            "this is a decent place to fish", "the bait keeps disappearing", "i'm after a few more trout",
            "salmon are coming in slowly", "need to grab more feathers from the bank", "the waterfall area is peaceful",
            "i might try fly fishing for a change", "my harpoon could use a rest", "tuna again, not bad",
            "swordfish would be a nice change", "i've got enough fish for dinner", "fishing guild is busy today",
            "the catherby shore is packed", "i should check the fishing shop", "these spots never stay still",
            "i'm nearly out of inventory space", "one more inventory of catches", "i forgot my lobster pot",
            "the fish are fighting back today", "i'll cook a batch after this", "anyone else fishing for levels?",
            "the sound of water is relaxing", "i need to sort out my fishing gear", "i'm hoping for a good catch",
            "this spot has been kind to me", "just a few more casts", "the bank is a long walk from here",
            "i should bring a better tool next time", "my fishing level is moving along", "i'm saving these for a slayer trip",
            "could use a fishing boost", "i wonder if the guild has room", "the dock is crowded this evening",
            "i've caught plenty for now", "that was a quick level", "i'll try another fishing spot",
            "i should have brought a tinderbox", "raw fish are taking over my bank", "might switch to lobsters soon",
            "the river is full of people today", "i'm nearly ready for sharks", "this is slower than i remembered",
            "time for another load", "i'm trying to catch enough trout", "i'm trying to catch enough salmon",
            "i'm trying to catch enough lobsters", "i'm trying to catch enough swordfish");
    private static final List<String> MINE = L(
            "so many rocks, so little ore", "mining is slow xp", "my pickaxe is ancient",
            "finally got some coal", "anyone know where the good rocks are?", "iron ore again...",
            "gem drop!", "need a better pickaxe", "clink clink clink",
            "the rocks never end", "got a clay, lol", "mining level 99 someday",
            "runite rocks are always taken", "coal is worth a lot lately", "smelting time",
            "my arms are sore", "the ore veins are looking promising", "i'm short on iron bars",
            "this rock is taking ages", "someone got to the mithril first", "the mining guild is packed",
            "i need to sharpen my pickaxe", "that was a lucky gem", "coal runs are never quick",
            "i'm filling up on iron ore", "the dwarven mines are busy", "i should smelt this batch tonight",
            "one more inventory of ore", "the rocks have respawned already", "i'm saving the gold for crafting",
            "anyone else hunting for gems?", "adamantite is hard to find quiet", "i've got a pile of clay now",
            "the desert quarry is roasting", "need to bring a waterskin next time", "this pickaxe has seen better days",
            "i should upgrade to rune", "the mining level is creeping up", "that coal vein was worth waiting for",
            "i'm after a bit more mithril", "the furnace is calling", "ore prices seem to change every day",
            "i need more bars for smithing", "the dwarves know a good mine", "i've found a quiet corner",
            "this is a decent place for iron", "the gem rocks are all taken", "i'll bank these before they disappear",
            "mining in the desert is rough", "i should bring a combat familiar", "the next level feels miles away",
            "finally found some adamantite", "i'm running out of pickaxe space", "there's always someone on the best rock",
            "i might try the living rock caverns", "the ore keeps piling up", "a little more coal should do it",
            "i've got enough for a smithing session", "that rock was worth the wait", "i need to check my mining urns",
            "the mine is quieter than usual", "i'm nearly done with this run", "just chasing a few more ores",
            "i should have brought a beast of burden", "the pickaxe swing animation is satisfying", "bank trip number three",
            "i'm collecting iron ore for a project", "i'm collecting coal for a project", "i'm collecting mithril ore for a project",
            "i'm collecting adamantite ore for a project", "i'm collecting gold ore for a project");
    private static final List<String> WOOD = L(
            "chop chop chop", "found a bird's nest!", "oak logs are cheap now",
            "need a bigger axe", "yews take forever", "magic trees are worth it",
            "this tree is huge", "woodcutting is so peaceful", "got a lot of logs",
            "burn them or sell them?", "another log in the bank", "timber!",
            "this axe is getting dull", "willows are crowded", "good spot for logs here",
            "who needs a fletcher?", "these trees are dropping quickly", "i'm after a few more willow logs",
            "the yew trees are all occupied", "this is a nice place to cut", "i should bring my inferno adze",
            "my hatchet needs an upgrade", "the nest landed right beside me", "another seed for the bank",
            "i wonder what's in this nest", "the trees around seers are busy", "i've got enough logs for now",
            "time to turn these into planks", "willows are great for quick runs", "i'm saving the magic logs",
            "the forest is peaceful today", "someone's already taken that tree", "i need to clear my inventory",
            "these oak logs add up fast", "the woodcutting guild would be handy", "i should check the price of yews",
            "my hatchet is doing fine", "just a few more cuts", "the branches keep getting in the way",
            "i'll fletch these when i'm done", "banking logs again, what a surprise", "the tree finally fell",
            "that was a good nest", "i'm running low on hatchet charges", "the jungle trees take a while",
            "teaks are worth the trip", "mahogany logs are piling up", "i need more logs for construction",
            "the sound of chopping is oddly calming", "i should bring a knife for fletching", "this tree has lasted ages",
            "the next level is getting close", "i'm making a small log run", "the yews have finally respawned",
            "i'll burn some of these later", "the maples are treating me well", "i need to repair my tool",
            "one more tree before banking", "this spot is better than expected", "the forest is full of woodcutters",
            "i've got a decent stack now", "those logs should sell nicely", "i'm keeping the nests for later",
            "i might try ivy for a change", "the adze is saving me time", "i should check my woodcutting urn",
            "i'm collecting oak logs for later", "i'm collecting willow logs for later", "i'm collecting maple logs for later",
            "i'm collecting yew logs for later", "i'm collecting magic logs for later");
    private static final List<String> COMBAT = L(
            "watch out for the big ones", "need to eat", "that hurt",
            "almost died there", "got a good drop!", "anyone want to fight?",
            "i should bring better food", "prayer helps a ton", "so many monsters here",
            "kill count is going up", "that boss is brutal", "my armour is damaged",
            "need more potions", "good fight", "i keep getting poisoned",
            "lost my special attack energy", "anyone got an antifire?", "taking a quick break from fighting",
            "that drop was rubbish", "run!", "that special attack came in handy",
            "i should have checked my prayer points", "the monster hit harder than expected", "need to restock my super sets",
            "i'm nearly out of prayer potions", "that was a close call", "the cannon is doing good work",
            "forgot to bring my slayer helmet", "this task is taking forever", "finally got the assignment done",
            "i need to talk to the slayer master", "that creature hits through armour", "i should use a different attack style",
            "my familiar is running low on time", "the drops are decent here", "i'm keeping an eye on my health",
            "this is a rough task", "the boss mechanics take some getting used to", "i need to recharge my prayer",
            "the minions are more annoying than the boss", "i've got a good kill streak going", "that was a messy fight",
            "i should bring a shield next trip", "the poison is wearing me down", "antipoison is always worth carrying",
            "i'm nearly out of food", "the next kill should finish the task", "anyone know the weakness for these?",
            "i forgot my combat bracelet", "my adrenaline is building up", "that ability hit hard",
            "i need to time my thresholds better", "the action bar takes getting used to", "i'm still learning the new combat system",
            "i miss the old special attack bar", "the boss dropped something useful", "that was a clean kill",
            "i need to switch my prayers faster", "my armour needs repairing", "the familiar is doing its job",
            "i should use a potion before the next one", "these creatures are weak to magic", "ranged seems better for this task",
            "melee is working fine so far", "i'm getting the hang of abilities", "the kill count is finally moving",
            "i should have brought a better shield", "this dungeon is full of aggressive monsters", "i need to pick up the drops",
            "that task was easier than expected", "i'm saving my ultimate for the boss", "the healing ability saved me there",
            "i need to watch my cooldowns", "i'm going to bank before the next task", "that was a nasty hit",
            "the boss is nearly down", "i'm keeping the drops this time", "i've got enough points for a reward",
            "slayer points are adding up", "the task streak is still intact", "i should ask for a new assignment",
            "these monsters are great experience", "the cannonballs are getting expensive", "i'm almost out of summoning scrolls",
            "the yak is carrying the spare loot", "that was worth the trip", "i need to refill my familiar pouch",
            "the aggression potion is wearing off", "i'm trying a different ability rotation", "i've got to repair my chaotic weapon",
            "the next special should finish it", "i should check the boss guide", "that drop made the whole trip",
            "i'm taking a quick bank break", "the combat level keeps climbing", "i need to work on my constitution",
            "the prayer bonus on this gear is nice", "i'm nearly finished with this assignment", "i'm saving my prayer potions for the boss",
            "i'm saving my super restores for the boss");
    private static final List<String> PK = L(
            "pkers around, be careful", "anyone seen a white dot?", "bank your valuables first",
            "don't skull for no reason", "stay out of multi", "watch your back out here",
            "protect item is a must", "can't escape that one", "who's brave enough to fight?",
            "run, run!", "this is risky", "i should've left my gear at home",
            "tele blocked! ugh", "good fight, gf", "nice hit",
            "oof that hurt", "wilderness is quiet", "anyone want a 1v1?",
            "my food ran out", "need to teleport out", "that was a lucky hit",
            "keep your eyes on the minimap", "i'm not risking my best gear", "someone just logged in nearby",
            "watch for teleblock", "i've got a bad feeling about this", "don't follow me into the trees",
            "i'm only risking what i can afford", "check your prayer before you cross", "that was a close escape",
            "the revs are making this place dangerous", "i saw a white dot move south", "i'm staying near the ditch",
            "don't forget your looting bag", "i'm keeping my protect prayer up", "that fight could have gone either way",
            "i'm not carrying anything valuable", "someone is waiting by the gate", "i should have brought a glory amulet",
            "the obelisk might get me out", "i'm watching the level difference", "don't get dragged into a team fight",
            "i'm just passing through the wildy", "that was a risky teleport", "i need to keep some food in reserve",
            "the chaos altar is busy", "i'm not taking the bait", "watch for people hiding off screen",
            "i'll hop worlds if this gets crowded", "that pker had a nasty spec", "i'm keeping my run energy up",
            "the ditch is safer than this", "i should have checked the wilderness level", "i'm not skulled today",
            "someone's camping the resource area", "i'm taking the long way around", "don't bring your whole cash stack",
            "i nearly clicked the wrong teleport", "the multi zone is a different story", "i'm keeping one eye on the minimap",
            "that was a clean escape", "i'm banking before going back", "i need to replace my lost supplies",
            "i'm not fighting in this gear", "the revenants are relentless", "someone is scouting the entrance",
            "i'll wait for the area to clear", "i'm watching for freezes", "that teleblock caught me off guard",
            "i should have used protect item", "the loot wasn't worth the risk", "i'm only here for a clue",
            "i'm heading back to a safe zone", "don't stand around with a skull", "i need to check my risk",
            "that team showed up quickly", "i'm keeping my teleport ready", "the wilderness is never predictable",
            "i'm not chasing anyone today", "i'll take the exit while it's clear", "that was closer than i'd like");
    private static final List<String> MARKET = L(
            "anyone selling dragon bones?", "price check on this?", "ge prices are wild today",
            "still waiting on my offer", "buying cheap, selling high", "who sells noted food?",
            "i bought too early", "flipping is hard work", "the ge is so busy",
            "anyone got coins to spare?", "need to sell this", "what's the price of nature runes?",
            "my buy offer never completes", "lowballing is a gamble", "buy limits are annoying",
            "my offer is still sitting there", "someone undercut my price again", "i should check the mid price",
            "the market is moving fast", "i'm trying to clear some bank space", "selling a few spare supplies",
            "buying runes in bulk today", "i need a better margin on this flip", "that item crashed overnight",
            "the price has bounced back a bit", "i should collect my finished offers", "someone bought the whole lot",
            "i'm waiting for the right price", "the exchange tax isn't helping", "i need to update my offers",
            "those herbs sell surprisingly well", "logs are moving quickly today", "i'm stocking up on potions",
            "does anyone know the current price?", "i've got too many unfinished offers", "i should stop panic buying",
            "the margins are getting smaller", "i'm looking for a quick flip", "that was a terrible buy",
            "i sold just before the price rose", "the market is full of merchants", "i'm buying supplies for a long trip",
            "anyone trading raw materials?", "i need some more nature runes", "the price checker would be useful",
            "i'm saving the coins for gear", "i'll leave that offer overnight", "the exchange is handy when it works",
            "i should compare a few prices", "someone filled my offer at last", "i'm selling off old quest items",
            "the price keeps changing", "i need to collect my coins", "i'm buying bones for prayer",
            "that was a decent deal", "i should sell these in smaller batches", "the buy limit is slowing me down",
            "i'm looking for cheap food", "i've got a few items to list", "the market is quieter than usual",
            "i might hold onto these for now", "anyone know if this is rising?", "i need to stop checking prices every minute",
            "i'm making room for a new flip", "that offer finally went through", "i'm buying gear for a new setup",
            "i should check the price history", "the ge saved me a long trade", "i've got some spare runes to sell",
            "i'm looking to buy some shark");
    private static final List<String> SKILL = L(
            "training some skills", "just got a level up!", "xp rates are good",
            "slow and steady", "this skill is such a grind", "good xp per hour here",
            "need one more level", "bonus xp would be nice", "skillcapes are so cool",
            "the grind is real", "learning as i go", "level 99 is the dream",
            "anyone got a guide for this?", "tips for faster levels?", "it's relaxing, honestly",
            "i'm working toward another skillcape", "the next level unlocks a useful method", "this is a nice change from combat",
            "i've been neglecting my artisan skills", "the experience is adding up slowly", "i'm trying to balance my skills",
            "one more requirement for that quest", "i should use my bonus experience wisely", "the skill guide is worth checking",
            "i'm getting closer to the milestone", "this method is steady at least", "i need to use my urns",
            "the daily challenge should help", "i'm saving supplies for double xp", "i'll switch skills after this inventory",
            "the skill outfit is helping a bit", "i need to unlock that training area", "i'm trying to avoid wasting materials",
            "this is a good place to use a familiar", "i should check the experience tracker", "the next level will take a while",
            "i'm finally training something different", "i need to finish the achievement", "the skillcape emote is worth it",
            "i'm working on my support skills", "this is more relaxing than bossing", "i've got a long way to 99",
            "the xp drop is satisfying", "i should train a few levels before questing", "i'm using the best method i can afford",
            "the outfit pieces are taking ages", "i need to restock my tools", "i'm almost at the level requirement",
            "i'll try a different training method", "the experience rate is decent", "i should use the portable tools",
            "i'm saving this boost for later", "the skill hall is pretty quiet", "i've been doing this in short sessions",
            "i'm making steady progress", "i need to check the skill requirements", "this method uses fewer supplies",
            "i'm nearly done with this level", "the next unlock should be useful", "i've got enough materials for another run",
            "i'm training while chatting", "the grind feels easier with company", "i should work on my neglected skills",
            "the challenge reward was handy", "i'm aiming for a trimmed cape someday", "i need to plan my next few levels",
            "the skill interface is useful", "i'm trying to get all my stats even", "i've got a new personal best",
            "this skill takes patience", "i'm nearly ready for the next method", "i should do my daily challenge before logging",
            "the bonus xp is going to good use", "i'll bank these and carry on", "i'm slowly filling out the skill tab",
            "the next milestone is within reach", "i've learned a better way to do this", "i'm training agility for a while",
            "i'm training herblore for a while", "i'm training fletching for a while");
    private static final List<String> DUNG = L(
            "anyone up for dungeoneering?", "need one more for a floor", "what complexity are we doing?",
            "i forgot to bind my weapon", "large floor after this?", "this floor is huge",
            "found a good ring", "token count is getting high", "daemonheim is spooky",
            "anyone want to team up?", "my smithing is useful down there", "so many rooms",
            "watch out for the boss", "party up?", "what floor are we starting on?",
            "i can make the armour if needed", "who has the gatestone?", "let's save the food for the boss",
            "i'll scout the next room", "we should clear the side rooms", "don't forget to bind your ammo",
            "i've got a decent weapon bound", "the key door is on the other side", "i'll make some more runes",
            "who can open this door?", "we need a higher level for that room", "the guardian doors slow us down",
            "i found the bonus room", "let's split up and explore", "i'll keep the group gate open",
            "the boss is through here", "we should use the gatestone network", "i'm short on supplies already",
            "this floor has a strange layout", "save your special for the boss", "i can make a platebody",
            "we need a law rune for that teleport", "the puzzle room is taking ages", "i'll grab the key from this room",
            "someone needs to make a gatestone", "we should check the map", "i'm carrying too many keys",
            "that room was worth opening", "the boss hit harder than expected", "i forgot to bind my arrows",
            "we need to clear the monsters first", "the skill door needs a higher level", "i'll make a potion for the group",
            "this floor is going smoothly", "who has the best dungeoneering level?", "let's finish the bonus rooms",
            "i'll tank while you open the door", "the resource dungeon is nearby", "we should share the food",
            "i've got the ferret puzzle", "the room needs a bit of teamwork", "that was a quick floor",
            "i'm saving tokens for a reward", "the ring upgrade is worth it", "we should reset after this floor",
            "i'll take the west path", "the eastern rooms are clear", "someone grab the ammo from the table",
            "the dungeon feels endless today");

    /** Replies when a player talks to a bot, by what they said. */
    private static final List<String> HELLO = L(
            "hey!", "hi there", "hello",
            "hey, what's up?", "hi, how's it going?", "yo",
            "hello friend", "hiya", "o/",
            "hey there", "hi!", "well hello",
            "hey, nice to see you", "greetings", "hey, how's your day going?",
            "hiya, what's happening?", "morning! how's the grind?", "evening everyone",
            "hello there, adventurer", "hey hey", "yo, how have you been?",
            "hiya folks", "good to see some familiar names", "welcome back",
            "hey, nice world choice", "how's it going over here?", "hello from the bank",
            "hey, anyone around?", "o/ how's everyone?", "hiya, hope you're having a good one",
            "well met", "hey there, good timing", "greetings, how goes it?",
            "hello again", "yo, what's the plan today?", "hey, all good?",
            "morning, everyone doing well?", "good evening, folks", "hi, mind if i join you?",
            "hey, fancy seeing you here", "hello, fellow grinder", "hiya, busy day?",
            "good to see you online", "hey, how's the game treating you?");
    private static final List<String> HOW = L(
            "i'm good, you?", "not bad, just training", "pretty good thanks",
            "can't complain", "doing alright, you?", "bit bored honestly",
            "all good here", "fine, just grinding", "great actually, got a level",
            "tired but ok", "doing well, just taking it easy", "pretty good, thanks for asking",
            "can't complain, got plenty to do", "all right, just working on a level", "not bad at all, how about you?",
            "a bit tired but still playing", "great, finally made some progress", "doing fine, just gathering supplies",
            "good thanks, enjoying the game", "could be better, but i'm alright", "well enough, just taking a break",
            "having a decent day so far", "good, got a quest finished earlier", "same as usual, grinding away",
            "not too bad, thanks", "i'm doing alright, just exploring", "pretty relaxed at the moment",
            "better now that i'm online", "doing good, how's your day?", "fine thanks, what about yourself?",
            "a little busy, but all good", "can't complain, the drops have been kind", "tired from skilling, honestly",
            "i'm good, just sorting my bank", "doing great, hope you are too");
    private static final List<String> THANKS = L(
            "no problem", "np", "anytime",
            "you're welcome", "happy to help", "no worries",
            "all good", "don't mention it", "cheers, appreciate it",
            "thanks a bunch", "much appreciated", "thanks for taking the time",
            "that's very helpful, thanks", "cheers for the info", "thanks, that saved me a trip",
            "appreciate the quick reply", "thanks for the hand", "you're a star, cheers",
            "many thanks", "cheers mate", "thanks, i'll give that a try",
            "really appreciate that", "thanks for pointing me in the right direction", "that helps a lot, cheers",
            "thanks for the advice", "nice of you, thanks", "thanks for sharing",
            "cheers, that was kind");
    private static final List<String> TRADE = L(
            "sorry, not trading right now", "nah, i'm good", "i'm busy right now",
            "maybe later", "not today, sorry", "i don't have anything to trade",
            "can't right now, sorry", "i'll pass, thanks", "not looking to buy anything, sorry",
            "i'm keeping my coins for now", "no thanks, just browsing", "i've already got what i need",
            "sorry, saving up at the moment", "not interested, but thanks", "i'll keep my items for now",
            "maybe another time, cheers", "i'm just passing through", "can't afford that right now",
            "not trading this inventory", "i'm all set, thanks", "i'd rather hold onto it",
            "sorry, i'm in the middle of something", "not after any offers today", "i'm only selling through the exchange",
            "i'll think about it", "thanks, but i'll decline", "i don't need any supplies right now",
            "not buying at the moment", "i'm waiting for another offer", "i've got a full trade window already",
            "sorry, keeping this for a quest", "not today, maybe later", "i'm just here to skill");
    private static final List<String> HELP = L(
            "sorry, i'm new too", "try asking in the clan chat", "i'm not sure, sorry",
            "check the wiki maybe?", "i wish i knew", "hm, not sure about that",
            "ask someone higher level", "good question, no idea", "the quest guide might have the requirements",
            "try checking the skill guide", "i'd look near the lodestone", "the wiki usually has a map for that",
            "you may need to speak to the quest npc first", "check your quest journal for clues", "i think the bank is just north of here",
            "try asking the slayer master", "you might need a higher skill level", "i'd bring food just in case",
            "the entrance should be marked on your map", "i'm not certain, so double check first", "the achievement diary lists the tasks",
            "try the official forums for a guide", "you can probably find that in a shop", "check the minimap for the nearest route",
            "i'd bank your valuables before going", "the quest requirements can be easy to miss", "maybe ask someone in your clan",
            "try speaking to the nearby npc again", "i think there's a shortcut nearby", "you may need a specific item to start it",
            "check whether you have the right spellbook", "the dungeon map should help you navigate", "i'd bring a teleport for the return trip",
            "look for a skill door in that area", "try a different world if the spot is crowded", "the game guide might explain the mechanic",
            "i'm not the best person to ask about that", "hope you find the answer");
    private static final List<String> QUESTION = L(
            "not sure honestly", "hm, good question", "i think so",
            "probably", "i don't think so", "no idea, sorry",
            "maybe?", "could be", "i wondered that too",
            "what do you think?", "depends who you ask", "yeah i think so",
            "are you doing a quest or training?", "is this your usual world?", "have you been here long?",
            "do you know if this spot is busy later?", "are you saving for anything special?", "which skill are you working on?",
            "have you tried this method before?", "is the next room through that door?", "do you play here often?",
            "are you waiting for someone?", "what are you planning to train next?", "did you get that drop today?",
            "are you part of a clan?", "is there a bank nearby?", "would this be faster with a familiar?",
            "do you know where the nearest shop is?", "are you doing the achievement diary?", "have you finished that quest yet?",
            "what's your favourite skill to train?", "is this world usually this quiet?", "do you want to team up?",
            "are you heading to the grand exchange?", "did you see that level up?", "which slayer master do you use?",
            "are you going for a skillcape?", "do you know the requirements for this?", "is that item hard to get?",
            "have you explored this dungeon before?", "are you staying here much longer?", "what are you working toward?");
    private static final List<String> LAUGH = L(
            "lol", "haha", "lmao",
            "that's funny", "xd", "hehe",
            "classic", "haha nice one", "haha, that got me",
            "lol, fair enough", "hehe, nice", "that's brilliant lol",
            "haha, classic moment", "lmao, didn't expect that", "okay, that was funny",
            "i actually laughed at that", "lol, well played", "haha, happens to everyone",
            "that's too good", "hehe, i see what you did there", "lol, amazing",
            "good one haha", "i can't argue with that", "haha, very true",
            "that made my day", "lol, absolutely", "well that's one way to do it",
            "haha, no way");
    private static final List<String> BYE = L(
            "see you!", "cya", "bye!",
            "take care", "later!", "good luck out there",
            "see ya around", "gtg too, bye", "catch you later",
            "i'm off for now, take care", "see you next time", "have a good one",
            "i'll catch you around", "logging out, take care", "until next time",
            "have fun out there", "cheers, i'm heading off", "time for me to go",
            "good luck with the levels", "enjoy the rest of your day", "i'll see you in game",
            "take it easy", "have a good grind", "later everyone, stay safe",
            "off to do something else, bye", "see you on the next trip", "i'm calling it a night",
            "happy adventuring");
    private static final List<String> GENERIC = L(
            "yeah", "true", "fair enough",
            "agreed", "right?", "i hear you",
            "ha, maybe", "interesting", "oh nice",
            "makes sense", "same here", "ok",
            "cool", "for sure", "i guess so",
            "ah i see", "sounds good", "really?",
            "lol ok", "oh yeah?", "hm",
            "nice one", "ha, true", "that makes sense to me",
            "couldn't have said it better", "fair point actually", "i hadn't thought of that",
            "that's one way to look at it", "sounds like a plan", "i'll keep that in mind",
            "not a bad idea", "yeah, probably best", "hard to disagree with that",
            "well, there you go", "i suppose you're right", "that would explain it",
            "good to know", "i can see that", "same sort of thing here",
            "maybe that's the answer", "i'll have to try it sometime", "could be worse",
            "that's worth remembering", "i was thinking the same thing", "quite possibly",
            "no arguments here", "that sounds about right", "we'll see how it goes");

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
