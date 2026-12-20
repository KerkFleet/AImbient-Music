 Gather Context
 Check if Triggering Change
    No: Return to start
    Yes: Check if cooldown timer complete
        Cooldown Incomplete: Is it a preempting trigger?
            Yes: Do a probability roll to play music
                Unsuccesful role: return to start
                Succesful role: Probability roll to generate new or reuse old
                    Unssuccesful role: Find old track similar to current context
                        If found similar: Play similar track, return to start
                        If similar not found: Fallback on generating new
                            If generation fail: Throw error, return to start
                            If generation succesful: Play generated track, return to start
                    Succesful roll: Attempt generating new track
                        If generation unsuccesful: Find old track similar to current context
                            If found similar: Play similar track, return to start
                            If similar not found: Throw error, return to start
                        If generation succesful: Play generated track, return to start
            No: Return to start
        Cooldown complete: Do a probability roll to play music
            Unsuccesful role: return to start
            Succesful role: Probability roll to generate new or reuse old
                Unssuccesful role: Find old track similar to current context
                    If found similar: Play similar track, return to start
                    If similar not found: Fallback on generating new
                        If generation fail: Throw error, return to start
                        If generation succesful: Play generated track, return to start
                Succesful roll: Attempt generating new track
                    If generation unsuccesful: Find old track similar to current context
                        If found similar: Play similar track, return to start
                        If similar not found: Throw error, return to start
                    If generation succesful: Play generated track, return to start

More simply:
1. Gather Context
2. Check Triggering Change → No: Return to start
3. Check Cooldown/Preemption → Blocked: Return to start  
4. Probability Roll (Play Music) → Failed: Return to start
5. Probability Roll (New vs. Reuse) 
   → Reuse: Find Similar → Play/Generate Fallback -> Log error, stick with silence, start algorithm over
   → Generate: Generate New → Similarity Fallback -> Log error, stick with silence, start algorithm over
6. Play Track & Reset Context
                        
Algorithm notes:
    Context Triggers & Configurable playback probabilities(0-1):
        - Major biome change - 0.1
        - Major time change - 0.1
        - Major height change - 0.1
        - Entering normal combat - 0.5
        - Entering boss combat - 1
        - Dimension Change - 0.8
        - Critical health change - 0.7
        - Major weather change - 0.1
        - Structure discovery - 0.2
    Gathered context for AI music generation and similarity comparison:
        - Biome
        - Weather
        - Time of day
        - Dimension
        - Underground?
        - Activity 
        - Height
        - Structure
        - Combat?
        - Boss vicinity?
        - Health level
        - Nearby mob count
        - Light level
        - Equipment
        - Mount?

The cooldown timer(explained below) should be reset after each succesful play. 

After a triggering change is detected, new context comparisons should be haulted until the current trigger has been completely evaluated, and music done playing if playback was succesful. This is to avoid overlapping triggers and playback requests. This can be managed through a simple state machine with states of Silent, Evaluating Trigger, Generating Music, Playing Music, or something like that. The detected trigger's associated probability should be set globally, or somewhere that the probability roll function can access it, so this is the probability that a track actually plays if it makes it past the cooldown or is preemptive. 

After any song play, error, or trigger that makes it to the probability roll function results in the old context being reset to the current context before continuing from the start of the algorithm again. This is to make sure we're only focusing on future triggers, not ones that may have occured while we were processing the previous trigger. This leaves ample space between triggers. 

Music frequency is based on a random range cooldown timer that can have three states:
    Rare: 8-12 minutes
    Normal: 6-10 minutes
    Frequent: 4-8 minutes

It costs money to generate new tracks, which is why there's a chance to play old music. New generation frequency is controlled by a configurable slider that goes 0-1 for the probability of succesful music playback being from a newly generated track as opposed to reusing an old one.

All generated tracks should be saved with metadata regarding the associated context that generated it. For playback that reuses previously generated tracks, tracks are selected based on similarity levels by comparing the current context to the track contexts. An organization scheme for the tracks will help for quick lookup of potential candidates before comparing similarity.

This mod gathers context, determines triggers, and ultimately sends the gathered context off to a server. The server parses the context for better understanding and readability, which is important because it is sent off to OpenAI, where it is used to generate a prompt for a music generation request. The prompt is sent to StabilityAI, where the audio is generated and returned to the server, which in turn, returns it to the mod with the appropriate format.

For these reasons, this mod needs a configuration screen option specifying a server url to connect to. The beauty of it is that while I will host a server for the users, and the my server will be the default url in the config, they have the option to connect to their own server. My server will require an api key, which will be injected automatically into a non-ui configuration variable if they choose to sign up for a subscription on my server. 

Context comparison should happen every second. We will use caching for help in efficiency when comparing contexts. Audio files should be carefully loaded and unloaded.

Normal combat will need a specific algorithm for detection. I propose the following 
Rule 1: 5+ mobs targeting = IMMEDIATE COMBAT
Rule 2: 3-4 mobs targeting + (weapon out OR damage taken) = COMBAT
Rule 3: 1-2 mobs targeting + multiple damage exchanges(damage given and damage received) = COMBAT

Boss combat will be based solely on vicinity to a boss. 

Combat is both preemptive, and can playback immediately if nothing else is playing (adhering to probabilities). 

An algorithm for activity detection for various activities will be needed.

Height changes are as follows:
Height Band	    Y-Level Range	Musical Context
"bedrock"	    Y < -32	        Deep underground, void proximity
"deepslate"	    -32 ≤ Y < 0 	Deepslate layer, deep caves
"stone"	        0 ≤ Y < 63	    Stone layer, underground
"surface"	    63 ≤ Y ≤ 100	Sea level, surface world
"mountains"	    100 < Y ≤ 250	Mountain heights, elevated terrain
"sky"	        Y > 250	        Sky building, extreme heights

Time changes should be 
Day -> Dusk
Dusk -> Night
Night -> Morning

Biome changes will utilize minecrafts tagging system avaialbe in this version. Similar tags will be grouped together into broader categories. Switching between broader categories are considered major biome changes, and are what are used for triggers. When a biome is unknown, we can fallback to a temperature comparison to determine if it is a major biome change. Those are grouped as follows: 

FORESTS -> Arrays.asList("minecraft:is_forest", "forge:is_forest", "forge:is_coniferous", "forge:is_birch");
JUNGLES_AND_DENSE -> Arrays.asList("minecraft:is_jungle", "forge:is_jungle", "forge:is_dense", "forge:is_lush");
MOUNTAINOUS -> Arrays.asList("minecraft:is_mountain", "forge:is_mountain", "minecraft:is_peak", "forge:is_peak", "minecraft:is_windswept", "forge:is_windswept");
GRASSLANDS -> Arrays.asList("minecraft:is_plains", "forge:is_plains", "minecraft:is_meadow", "forge:is_meadow", "minecraft:is_sparse");
DESERTS_AND_BADLANDS -> Arrays.asList("minecraft:is_desert", "forge:is_desert", "forge:is_dry", "forge:is_hot", "minecraft:is_badlands", "forge:is_badlands");
SAVANNAS -> Arrays.asList("minecraft:is_savanna", "forge:is_savanna");
WETLANDS_AND_SWAMPS -> Arrays.asList("minecraft:is_swamp", "forge:is_swamp");
AQUATIC -> Arrays.asList("minecraft:is_ocean", "forge:is_ocean", "minecraft:is_river", "forge:is_river", "minecraft:is_beach", "forge:is_beach");
COLD_AND_TAIGA -> Arrays.asList("minecraft:is_snowy", "forge:is_cold", "minecraft:is_taiga", "forge:is_taiga");
MUSHROOM -> Arrays.asList("minecraft:is_mushroom", "forge:is_mushroom");
END -> Arrays.asList("minecraft:is_end", "forge:is_end", "forge:is_cold/end", "forge:is_dry/end");
NETHER -> Arrays.asList("minecraft:is_nether", "forge:is_nether", "forge:is_hot/nether", "forge:is_dry/nether");
CAVES_AND_UNDERGROUND -> Arrays.asList("forge:is_cave");
VOID -> Arrays.asList("forge:is_void");
UNKNOWN -> Collections.emptyList();

A critical health change is defined as falling below 30% health. 

Major weather changes include changing to snow, rain, thunderstorm, etc. 

Structure discovery is obvious.

A point should be made to make it possible to detect any number of activities.

Buffers/debouncing needs to be implemented for many scenarios, including rapid biome changes, height changes, activity changes, combat changes, as these could change rapidly, and we don't want rapid triggers, or false context changes.  