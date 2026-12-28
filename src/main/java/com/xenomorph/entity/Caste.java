package com.xenomorph.entity;

import java.util.EnumSet;
import static com.xenomorph.entity.Attack.*;

/** All adult-form xenomorph castes. biped: 0=quad only, 1=can switch, 2=biped only. */
public enum Caste {
    //          id          hp   dmg spd   scl  stance crest tubes arms dreads color attacks
    DRONE      ("drone",     30, 5, .34f, 1.00f, 1, 0, true,  false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, POUNCE, FRENZY, DROP_STRIKE)),
    WARRIOR    ("warrior",   44, 7, .36f, 1.10f, 1, 1, true,  false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, POUNCE, CREST_RAM, DROP_STRIKE)),
    PRAETORIAN ("praetorian",90, 10,.30f, 1.45f, 1, 2, true,  false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, SLAM, SCREECH, CREST_RAM, STOMP)),
    QUEEN      ("queen",    260, 16,.26f, 2.10f, 2, 2, true,  true,  false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, IMPALE, SLAM, SCREECH, LAY, SUMMON, CREST_RAM)),
    RUNNER     ("runner",    22, 4, .52f, 0.80f, 0, 0, false, false, false, EnumSet.of(CLAW_L, CLAW_R, TAIL_SWEEP, BITE, GRAB, POUNCE, DEATH_ROLL, FRENZY, DROP_STRIKE, SPIT)),
    CRUSHER    ("crusher",  120, 12,.27f, 1.30f, 0, 3, false, false, false, EnumSet.of(CLAW_L, CLAW_R, SLAM, CHARGE, TAIL_SWEEP, BITE, HORN_TOSS, STOMP)),
    SPITTER    ("spitter",   34, 5, .33f, 1.05f, 1, 0, true,  false, false, EnumSet.of(CLAW_L, CLAW_R, TAIL_STAB, BITE, SPIT, VOLLEY, LOB, DROP_STRIKE)),
    RAVAGER    ("ravager", 120, 14, 0.38f, 1.9f, 1, 1, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, POUNCE, SCREECH, BLADE_FLURRY, FRENZY)),
    LURKER     ("lurker",    40, 8, .40f, 1.10f, 1, 0, false, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, BITE, GRAB, POUNCE, SHADOW_STRIKE, DROP_STRIKE)),
    SENTINEL   ("sentinel", 34, 6, 0.46f, 0.95f, 0, 4, false, false, false, EnumSet.of(CLAW_L, CLAW_R, TAIL_STAB, BITE, POUNCE, DROP_STRIKE)),
    CARRIER    ("carrier",   36, 5, .34f, 1.05f, 1, 0, true,  false, false, EnumSet.of(CLAW_L, CLAW_R, TAIL_STAB, BITE, POUNCE, FACE_TOSS, DROP_STRIKE)),
    PREDALIEN  ("predalien",150, 14,.36f, 1.55f, 1, 5, true,  false, true,  EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, SLAM, SCREECH, POUNCE, IMPREGNATE, FRENZY, DROP_STRIKE)),
    NEOMORPH   ("neomorph",  36, 7, .42f, 1.00f, 2, 6, false, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, BITE, POUNCE, FLAIL, SPORE, LEAP_SLASH, DROP_STRIKE)),
    NEWBORN    ("newborn",   80, 9, .34f, 1.50f, 2, 6, false, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, GRAB, SLAM, BITE, SCREECH, GRAB_SLAM, STOMP, FLAIL)),
    DEACON     ("deacon",    38, 6, .40f, 1.00f, 1, 7, false, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, BITE, GRAB, POUNCE, LEAP_SLASH, DROP_STRIKE)),
    BOILER     ("boiler", 50, 6, 0.22f, 1.25f, 2, 0, true, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, DETONATE)),
    PROTOMORPH ("protomorph",55, 9, .38f, 1.15f, 1, 1, false, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, POUNCE, DEATH_ROLL, DROP_STRIKE)),
    STALKER    ("stalker", 60, 10, 0.38f, 1.25f, 1, 0, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, POUNCE)),
    MATRIARCH  ("matriarch", 320, 18, 0.26f, 2.3f, 2, 2, true, true, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, IMPALE, SLAM, SCREECH, LAY, SUMMON, VOLLEY)),
    EMPRESS    ("empress", 400, 20, 0.25f, 2.5f, 2, 2, true, true, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, IMPALE, SLAM, SCREECH, LAY, SPIT, SUMMON, STOMP)),
    QUEEN_MOTHER ("queen_mother", 600, 24, 0.24f, 3.0f, 2, 2, true, true, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, IMPALE, SLAM, SCREECH, LAY, SPIT, SUMMON, STOMP, GRAB_SLAM)),
    KING       ("king", 300, 22, 0.28f, 2.2f, 2, 3, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, SLAM, SCREECH, CHARGE, GRAB_SLAM, STOMP, HORN_TOSS)),
    CHARGER    ("charger", 90, 11, 0.45f, 1.3f, 0, 3, false, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, CHARGE, POUNCE, HORN_TOSS)),
    BRUTE      ("brute", 260, 20, 0.3f, 2.6f, 1, 5, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, SLAM, CHARGE, TAIL_SWEEP, BITE, GRAB, STOMP, CREST_RAM)),
    PATHOGEN_RUNNER ("pathogen_runner", 24, 4, 0.52f, 0.85f, 0, 6, false, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, POUNCE, DEATH_ROLL, FRENZY, DROP_STRIKE)),
    PATHOGEN_BLIGHT ("pathogen_blight", 40, 5, 0.34f, 1.05f, 0, 6, false, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, LOB, SPORE, DROP_STRIKE)),
    PATHOGEN_BRUTE ("pathogen_brute", 95, 16, 0.3f, 1.15f, 1, 6, false, false, false, EnumSet.of(CLAW_L, CLAW_R, SLAM, STOMP, BITE, CHARGE)),
    PATHOGEN_QUEEN ("pathogen_queen", 280, 17, 0.3f, 2.1f, 2, 6, false, true, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, IMPALE, SLAM, SCREECH, STOMP, VOLLEY, LOB, SPORE, SUMMON)),
    BURSTER    ("burster", 22, 6, 0.5f, 0.85f, 0, 0, false, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, POUNCE, DETONATE, DROP_STRIKE)),
    PROWLER    ("prowler", 44, 9, 0.46f, 0.95f, 0, 3, false, false, false, EnumSet.of(CLAW_L, CLAW_R, TAIL_STAB, BITE, POUNCE, DEATH_ROLL, DROP_STRIKE)),
    BULL_ALIEN ("bull_alien", 130, 13, 0.42f, 1.4f, 0, 3, true, false, false, EnumSet.of(CLAW_L, CLAW_R, SLAM, CHARGE, BITE, TAIL_STAB, HORN_TOSS)),
    ARACHNID   ("arachnid", 55, 9, 0.48f, 1.15f, 0, 0, false, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, BITE, POUNCE, LEAP_SLASH, DROP_STRIKE)),
    // super-predalien: scarred, towering, on the Predalien frame
    BERSERKER  ("berserker", 130, 15, 0.5f, 1.5f, 1, 5, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, SLAM, SCREECH, POUNCE, IMPREGNATE, FRENZY, CHARGE, BLADE_FLURRY, STOMP)),
    // Aliens: Genocide - red strain that wages war on the black hive: kill first, ask never
    RED_DRONE  ("red_drone",  38, 8, .40f, 1.00f, 1, 0, true,  false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, POUNCE, FRENZY, BLADE_FLURRY, DROP_STRIKE)),
    RED_WARRIOR("red_warrior",58, 10,.41f, 1.22f, 1, 1, true,  false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, POUNCE, FRENZY, CREST_RAM, STOMP, DROP_STRIKE)),
    RED_QUEEN_MOTHER("red_queen_mother", 380, 22, .27f, 2.4f, 2, 2, true, true, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, IMPALE, SLAM, SCREECH, LAY, SUMMON, STOMP, GRAB_SLAM, CREST_RAM, FRENZY)),
    // natural apex caste: beyond even the Queen Mother, pure combat specialist (the "Rogue King" is the id "king")
    TRUE_KING  ("true_king", 700, 30, .34f, 3.2f, 2, 3, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, IMPALE, SLAM, SCREECH, SUMMON, STOMP, GRAB_SLAM, CHARGE, FRENZY, BLADE_FLURRY, CREST_RAM, HORN_TOSS)),
    // Alien: Resurrection lab clone
    CLONE_XENOMORPH("clone_xenomorph", 40, 8, .38f, 1.05f, 1, 1, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, POUNCE, FRENZY, DROP_STRIKE, SPIT)),
    WHITE_HYBRID ("white_hybrid", 72, 12, 0.44f, 1.15f, 1, 0, false, false, true, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, BITE, GRAB, POUNCE, FIREARM, SHADOW_STRIKE, LEAP_SLASH, BLADE_FLURRY, FRENZY, DROP_STRIKE)),
    WHITE_KING ("white_king", 420, 24, 0.34f, 2.4f, 2, 3, false, false, true, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, SLAM, SCREECH, STOMP, GRAB_SLAM, FIREARM, FRENZY)),
    // K-Series: acid-immune, tougher and harder-hitting versions of each rank
    K_WARRIOR  ("k_warrior",  96, 14, .38f, 1.2f, 1, 1, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, POUNCE, FRENZY, CREST_RAM, STOMP, DROP_STRIKE)),
    K_FATALIS  ("k_fatalis", 170, 20, .40f, 1.5f, 1, 5, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, IMPALE, SLAM, SCREECH, STOMP, GRAB_SLAM, CHARGE, FRENZY, BLADE_FLURRY)),
    K_DRONE    ("k_drone", 64, 10, 0.38f, 1.0f, 1, 0, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, POUNCE, FRENZY, DROP_STRIKE)),
    K_PRAETORIAN ("k_praetorian", 150, 17, 0.32f, 1.55f, 1, 2, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, SLAM, SCREECH, CREST_RAM, STOMP, FRENZY)),
    K_QUEEN    ("k_queen", 340, 22, 0.27f, 2.2f, 2, 2, true, true, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, IMPALE, SLAM, SCREECH, LAY, SUMMON, CREST_RAM, STOMP)),
    K_RUNNER   ("k_runner", 44, 7, 0.55f, 0.92f, 0, 0, false, false, false, EnumSet.of(CLAW_L, CLAW_R, TAIL_SWEEP, BITE, GRAB, POUNCE, DEATH_ROLL, FRENZY, DROP_STRIKE, SPIT)),
    K_RAVAGER  ("k_ravager", 170, 18, 0.38f, 1.9f, 1, 1, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, POUNCE, SCREECH, BLADE_FLURRY, FRENZY)),
    K_CARRIER  ("k_carrier", 78, 8, 0.34f, 1.25f, 1, 0, true, false, false, EnumSet.of(CLAW_L, CLAW_R, TAIL_STAB, BITE, GRAB, POUNCE, FACE_TOSS))
    // Clone strain (Alien: Resurrection lab): full caste ladder, human DNA in the mix
   ,
    CLONE_WARRIOR ("clone_warrior", 58, 10, 0.39f, 1.1f, 1, 1, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, POUNCE, CREST_RAM, STOMP, FRENZY, DROP_STRIKE, SPIT)),
    CLONE_PRAETORIAN ("clone_praetorian", 100, 12, 0.31f, 1.5f, 1, 2, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, SLAM, SCREECH, CREST_RAM, STOMP, FRENZY, SPIT)),
    CLONE_QUEEN ("clone_queen", 280, 17, 0.27f, 2.1f, 2, 2, true, true, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, IMPALE, SLAM, SCREECH, LAY, SUMMON, CREST_RAM, STOMP))
    // Xenopedia castes added in the second pass
   ,
    WORKER     ("worker", 26, 3, 0.34f, 0.8f, 1, 0, false, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE)),
    PALATINE   ("palatine", 220, 18, 0.33f, 2.0f, 1, 5, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, SLAM, SCREECH, STOMP, CHARGE, FRENZY, GRAB_SLAM)),
    SMASHER    ("smasher", 72, 11, 0.38f, 1.15f, 1, 3, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, BITE, CREST_RAM, CHARGE, GRAB, POUNCE)),
    SPIKER     ("spiker", 140, 13, 0.26f, 1.5f, 0, 5, false, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, VOLLEY, SLAM, STOMP, TAIL_SWEEP)),
    WARDEN     ("warden", 190, 15, 0.3f, 1.8f, 1, 2, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, SLAM, SCREECH, CREST_RAM, STOMP, LOB, VOLLEY)),
    EXPLODER   ("exploder", 22, 5, 0.5f, 0.85f, 0, 0, false, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, POUNCE, DETONATE, DROP_STRIKE)),
    HARBINGER  ("harbinger", 110, 14, 0.34f, 1.4f, 1, 6, false, true, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, BITE, GRAB, MULTI_STAB, FRENZY, POUNCE, SPORE)),
    PREDALIEN_QUEEN ("predalien_queen", 330, 22, 0.3f, 2.4f, 2, 2, true, true, true, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, IMPALE, SLAM, SCREECH, LAY, SUMMON, CREST_RAM, STOMP, FRENZY, GRAB_SLAM)),
    SNATCHER   ("snatcher", 42, 9, 0.62f, 1.0f, 0, 0, false, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, POUNCE, GRAB, DROP_STRIKE))
    // host-derived (DNA reflex): born from these vanilla animals
   ,
    PANTHER    ("panther_alien", 38, 9, 0.55f, 1.05f, 0, 0, false, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, POUNCE, DEATH_ROLL, FRENZY, DROP_STRIKE)),
    GOAT       ("goat_alien", 46, 9, 0.46f, 1.0f, 0, 3, false, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, CHARGE, HORN_TOSS, POUNCE)),
    BAT        ("bat_alien", 20, 5, 0.52f, 0.8f, 1, 0, false, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, POUNCE, LEAP_SLASH, DROP_STRIKE)),
    WINTERBEAST ("winterbeast", 160, 14, 0.3f, 1.7f, 0, 5, false, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, BITE, SLAM, CHARGE, STOMP, TAIL_SWEEP)),
    DOG_QUEEN  ("dog_queen", 230, 15, 0.36f, 1.7f, 0, 2, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, IMPALE, SLAM, SCREECH, LAY, SUMMON, CREST_RAM, POUNCE)),
    REAPER     ("reaper", 52, 10, 0.4f, 1.05f, 1, 0, false, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, BITE, GRAB, POUNCE, FRENZY))
    // Xenopedia variants, third pass
   ,
    FLYING_QUEEN ("flying_queen", 250, 16, 0.3f, 2.1f, 2, 2, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, IMPALE, SLAM, SCREECH, LAY, SUMMON, CREST_RAM, LEAP_SLASH, DROP_STRIKE)),
    VAMPIRIC_QUEEN ("vampiric_queen", 240, 17, 0.32f, 2.0f, 2, 2, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, IMPALE, SLAM, SCREECH, LAY, SUMMON, CREST_RAM, FRENZY, LEAP_SLASH)),
    IRRADIATED ("irradiated_xeno", 70, 10, 0.34f, 1.15f, 1, 1, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, BITE, SPORE, STOMP, POUNCE)),
    SCORCHED   ("scorched_xeno", 80, 11, 0.36f, 1.15f, 1, 1, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, BITE, CHARGE, POUNCE, FRENZY)),
    TITAN      ("titan_xeno", 520, 30, 0.3f, 3.4f, 2, 2, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, SLAM, SCREECH, STOMP, GRAB_SLAM, CHARGE, CREST_RAM)),
    WRAITH     ("wraith_xeno", 60, 12, 0.4f, 1.1f, 1, 0, false, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, BITE, GRAB, SHADOW_STRIKE, DROP_STRIKE, POUNCE)),
    ARMORED    ("armored_xeno", 110, 12, 0.3f, 1.3f, 1, 2, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_SWEEP, BITE, GRAB, SLAM, STOMP, CREST_RAM)),
    TUSKED     ("tusked_xeno", 85, 13, 0.36f, 1.2f, 1, 3, true, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, CHARGE, HORN_TOSS, POUNCE, SLAM)),
    IMP        ("imp", 30, 6, 0.46f, 0.8f, 0, 0, false, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, POUNCE, DROP_STRIKE, GRAB))
   ,
    ALPHA      ("alpha_xeno", 130, 14, 0.34f, 1.55f, 1, 3, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, SLAM, CHARGE, HORN_TOSS, CREST_RAM)),
    CRAWLER    ("crawler", 50, 8, 0.42f, 1.1f, 0, 0, true, true, false, EnumSet.of(CLAW_L, CLAW_R, BITE, SPIT, VOLLEY, LOB, POUNCE, DROP_STRIKE)),
    BIOMORPH   ("biomorph", 90, 12, 0.38f, 1.4f, 1, 0, false, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, BITE, GRAB, POUNCE, SHADOW_STRIKE, DROP_STRIKE)),
    SIREN      ("siren", 42, 5, 0.44f, 1.0f, 1, 0, true, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, SCREECH, SUMMON, DROP_STRIKE)),
    SEVEN      ("seven_drone", 85, 10, 0.38f, 1.0f, 1, 0, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, BITE, GRAB, SUMMON, FRENZY)),
    THRASHER   ("thrasher", 300, 24, .30f, 2.2f, 0, 5, false, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, SLAM, STOMP, CHARGE, GRAB_SLAM, HORN_TOSS, VOMIT)),
    ULTRAMORPH ("ultramorph", 240, 20, .36f, 2.2f, 1, 2, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, GRAB, SLAM, SCREECH, STOMP, GRAB_SLAM, FRENZY, CREST_RAM)),
    BIODRONE   ("biodrone", 40, 6, .34f, 1.0f, 1, 0, true, false, false, EnumSet.of(CLAW_L, CLAW_R, TAIL_STAB, BITE)),
    INFECTOID  ("infectoid", 32, 6, .30f, 1.0f, 2, 0, false, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, FLAIL, GRAB)),
    SYMBIOTIC  ("symbiotic_brute", 280, 22, .30f, 2.4f, 1, 5, false, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, SLAM, STOMP, CHARGE, GRAB_SLAM, BITE, VOLLEY)),
    BELLYBURSTER("bellyburster", 18, 5, .46f, .6f, 0, 0, false, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, POUNCE)),
    BLOODBURSTER("bloodburster", 20, 6, .44f, .65f, 0, 0, false, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, POUNCE, DROP_STRIKE)),
    GOREBURSTER("goreburster", 34, 7, .38f, .8f, 0, 0, false, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, POUNCE, DETONATE)),
    // --- mutant lineage: xenomorph takes on the Mutant Monsters mutants (zombie / skeleton / creeper / enderman / snow golem)
    HULK_XENO  ("hulk_xeno", 220, 18, .30f, 2.3f, 2, 3, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, BITE, TAIL_STAB, TAIL_SWEEP, SLAM, STOMP, SEISMIC, HURL, ROAR_BLAST)),
    BONE_XENO  ("bone_xeno", 160, 9, .36f, 1.9f, 1, 2, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, BITE, TAIL_STAB, TAIL_SWEEP, SPIT, FACE_TOSS, BONE_SHOT, BONE_BARRAGE, RIB_CRUSH)),
    BLAST_XENO ("blast_xeno", 180, 10, .30f, 1.9f, 1, 1, true, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, TAIL_STAB, SLAM, POUNCE, SPIT, BLAST_CHARGE, MINION_BURST)),
    VOID_XENO  ("void_xeno", 260, 14, .38f, 2.4f, 1, 2, true, false, true, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, BITE, TAIL_STAB, TAIL_SWEEP, GRAB, IMPREGNATE, SHADOW_STRIKE, TELE_SMASH, ROAR_BLAST, CLONE_SPLIT, THROW_BLOCK)),
    FROST_XENO ("frost_xeno", 140, 9, .30f, 1.7f, 1, 1, true, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, TAIL_STAB, TAIL_SWEEP, SLAM, THROW_BLOCK, SPIT, GRAB)),
    // --- Mutant More lineage
    WITHER_XENO ("wither_xeno", 220, 12, .42f, 2.0f, 1, 2, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, BLADE_FLURRY, LEAP_SLASH, TAIL_STAB, BITE, WITHER_SLASH, WITHER_BOMB)),
    BLAZE_XENO  ("blaze_xeno", 240, 8, .28f, 2.0f, 1, 1, true, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, TAIL_SWEEP, SLAM, VOMIT, FIRE_VOLLEY)),
    SHULKER_XENO("shulker_xeno", 200, 9, .24f, 1.8f, 0, 3, true, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, TAIL_STAB, TELE_SMASH, SHULKER_STORM, SHELL_GUARD)),
    HUSK_XENO   ("husk_xeno", 260, 16, .26f, 2.3f, 2, 3, true, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, SLAM, SEISMIC, THROW_BLOCK, QUICKSAND, ROAR_BLAST)),
    HOG_XENO    ("hog_xeno", 230, 15, .36f, 2.1f, 0, 4, true, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, TAIL_SWEEP, STOMP, CHARGE, HORN_TOSS)),
    FROZEN_XENO ("frozen_xeno", 210, 10, .22f, 2.1f, 2, 2, true, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, SLAM, THROW_BLOCK, ICE_SMASH, ICICLE_VOLLEY)),
    CHIMERA_QUEEN("chimera_queen", 700, 22, .27f, 2.6f, 2, 2, true, true, true, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, IMPALE, SLAM, LAY, SUMMON, SEISMIC, ROAR_BLAST, CLONE_SPLIT, MINION_BURST, BONE_BARRAGE, QUICKSAND, THORN_PATCH)),
    JUNGLE_XENO ("jungle_xeno", 240, 12, .30f, 2.2f, 1, 2, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, BITE, TAIL_STAB, GRAB, WEB, THORN_PATCH, GUST, ROAR_BLAST)),
    // --- host-derived, aquatic, burster, Alien: Earth and crossover castes
    GORILLA_XENO ("gorilla_xeno", 170, 17, 0.3f, 2.0f, 2, 3, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, SLAM, STOMP, GRAB, BITE, GRAB_SLAM)),
    RHINO_XENO ("rhino_xeno", 230, 20, 0.3f, 2.1f, 0, 3, false, false, false, EnumSet.of(CLAW_L, CLAW_R, CHARGE, HORN_TOSS, STOMP, SLAM, TAIL_SWEEP)),
    CROCODILE_XENO ("crocodile_xeno", 125, 15, 0.28f, 1.7f, 0, 0, false, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, DEATH_ROLL, GRAB, POUNCE, TAIL_SWEEP)),
    SCORPION_XENO ("scorpion_xeno", 105, 12, 0.34f, 1.6f, 0, 1, false, false, false, EnumSet.of(CLAW_L, CLAW_R, TAIL_STAB, GRAB, SPIT, TAIL_SWEEP)),
    SNAKE_XENO ("snake_xeno", 60, 9, 0.4f, 1.2f, 0, 0, false, false, false, EnumSet.of(BITE, GRAB, DEATH_ROLL, POUNCE, TAIL_SWEEP, SPIT)),
    MANTIS_XENO ("mantis_xeno", 95, 13, 0.38f, 1.5f, 1, 1, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, LEAP_SLASH, BLADE_FLURRY, BITE, TAIL_STAB)),
    SAURIAN_XENO ("saurian_xeno", 115, 13, 0.36f, 1.6f, 1, 2, true, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, POUNCE, TAIL_STAB, TAIL_SWEEP, LEAP_SLASH)),
    LIONWORM_XENO ("lionworm_xeno", 150, 14, 0.3f, 1.8f, 0, 0, false, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, GRAB, DEATH_ROLL, POUNCE, TAIL_SWEEP)),
    JOCKEY_XENO ("jockey_xeno", 70, 10, 0.45f, 1.3f, 1, 1, false, false, false, EnumSet.of(CLAW_L, CLAW_R, POUNCE, BITE, LEAP_SLASH, TAIL_STAB, STOMP, VOMIT)),
    DOLPHIN_XENO ("dolphin_xeno", 90, 11, 0.55f, 1.5f, 0, 0, false, false, false, EnumSet.of(BITE, POUNCE, TAIL_SWEEP, CLAW_L, CLAW_R)),
    SHARK_XENO ("shark_xeno", 140, 16, 0.55f, 1.8f, 0, 1, false, false, false, EnumSet.of(BITE, DEATH_ROLL, POUNCE, TAIL_SWEEP, GRAB)),
    BELUGA_XENO ("beluga_xeno", 130, 12, 0.45f, 1.8f, 0, 0, false, false, false, EnumSet.of(BITE, POUNCE, TAIL_SWEEP, SLAM, CLAW_L, CLAW_R)),
    SWIMMER_XENO ("swimmer_xeno", 75, 9, 0.5f, 1.3f, 0, 0, false, false, false, EnumSet.of(BITE, POUNCE, TAIL_SWEEP, CLAW_L, CLAW_R)),
    GIANT_BURSTER ("giant_burster", 110, 12, 0.28f, 1.9f, 0, 0, false, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, GRAB, SLAM, TAIL_SWEEP)),
    MULTIBURSTER ("multiburster", 70, 8, 0.36f, 1.4f, 0, 0, false, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, POUNCE, TAIL_SWEEP)),
    BODYBURSTER ("bodyburster", 60, 10, 0.34f, 1.3f, 0, 0, false, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, DETONATE)),
    QUEEN_BURSTER ("queen_burster", 200, 15, 0.28f, 2.0f, 0, 2, false, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, GRAB, SLAM, TAIL_STAB, LAY, SUMMON)),
    ABOMINATION ("abomination", 200, 19, 0.34f, 2.0f, 1, 5, true, false, true, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, BITE, GRAB, STOMP, TAIL_STAB, TAIL_SWEEP, FRENZY)),
    LARVA ("larva", 12, 3, 0.3f, 0.55f, 0, 0, false, false, false, EnumSet.of(BITE, CLAW_L, CLAW_R)),
    EARTH_XENO ("earth_xeno", 55, 8, 0.38f, 1.15f, 1, 1, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, POUNCE)),
    NECROMORPH_XENO ("necromorph_xeno", 120, 15, 0.34f, 1.7f, 1, 0, false, true, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, BLADE_FLURRY, TAIL_STAB, BITE, GRAB, FLAIL)),
    TERMINATOR_XENO ("terminator_xeno", 180, 18, 0.3f, 1.9f, 2, 2, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, FIREARM, SLAM, BITE, TAIL_STAB)),
    // --- host-derived, aquatic, burster, Alien: Earth and crossover castes
    XENOBORG ("xenoborg", 190, 16, 0.3f, 2.0f, 2, 2, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, FIREARM, BLADE_FLURRY, SLAM, BITE)),
    TARKATAN_XENO ("tarkatan_xeno", 150, 15, 0.4f, 1.8f, 1, 1, true, true, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, BLADE_FLURRY, MULTI_STAB, LEAP_SLASH, BITE, TAIL_STAB)),
    PHANTOM_XENO ("phantom_xeno", 120, 13, 0.42f, 1.8f, 1, 2, true, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, SHADOW_STRIKE, LEAP_SLASH, POUNCE, BITE, TAIL_SWEEP)),
    GODZILLAMORPH("godzillamorph", 1000, 38, .22f, 4.5f, 2, 3, true, false, false, EnumSet.of(CLAW_L, CLAW_R, BITE, STOMP, SLAM, TAIL_SWEEP, ROAR_BLAST, ACID_BEAM)),
    // --- Pathogen strain, by host: another xenomorph, livestock, vermin, people
    PATHOGEN_DRONE ("pathogen_drone", 46, 8, 0.38f, 1.15f, 1, 6, false, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, TAIL_STAB, TAIL_SWEEP, BITE, POUNCE, DROP_STRIKE)),
    PATHOGEN_STALKER ("pathogen_stalker", 34, 7, 0.46f, 0.95f, 0, 6, false, true, false, EnumSet.of(CLAW_L, CLAW_R, BITE, POUNCE, MULTI_STAB, LEAP_SLASH)),
    PATHOGEN_POPPER ("pathogen_popper", 8, 3, 0.44f, 0.45f, 0, 6, false, false, false, EnumSet.of(BITE, POUNCE, DETONATE)),
    PATHOGEN_HUSK ("pathogen_husk", 22, 5, 0.25f, 1.0f, 2, 6, false, false, false, EnumSet.of(CLAW_L, CLAW_R, DOUBLE_CLAW, BITE, FLAIL));

    public final String id;
    public final float hp, dmg, speed, scale;
    public final int stance, crest;
    public final boolean tubes, extraArms, dreads;
    public final EnumSet<Attack> attacks;

    Caste(String id, float hp, float dmg, float speed, float scale, int stance, int crest, boolean tubes,
          boolean extraArms, boolean dreads, EnumSet<Attack> attacks) {
        this.id = id; this.hp = hp; this.dmg = dmg; this.speed = speed; this.scale = scale; this.stance = stance;
        this.crest = crest; this.tubes = tubes; this.extraArms = extraArms; this.dreads = dreads; this.attacks = attacks;
    }
    public boolean canBiped() { return stance >= 1; }
    public boolean canQuad() { return stance <= 1; }

    /** Body mass feel: >1 = heavy (bigger knockback, slower gait, impact shake); <1 = light. */
    public float weight() {
        return switch (this) {
            case GODZILLAMORPH -> 3.2f; case CHIMERA_QUEEN -> 2.1f; case HULK_XENO, HUSK_XENO -> 1.9f; case HOG_XENO -> 1.7f; case FROZEN_XENO, JUNGLE_XENO, BLAZE_XENO -> 1.4f; case SHULKER_XENO -> 1.5f; case WITHER_XENO -> 0.9f; case BLAST_XENO -> 1.3f; case VOID_XENO -> 1.2f; case FROST_XENO -> 1.2f; case BONE_XENO -> 1.0f; case QUEEN_MOTHER -> 2f; case TRUE_KING -> 2.3f; case SYMBIOTIC -> 1.8f; case ULTRAMORPH -> 1.5f; case THRASHER -> 2.0f; case ALPHA -> 1.4f; case TITAN -> 2.6f; case ARMORED -> 1.5f; case TUSKED -> 1.3f; case WINTERBEAST -> 1.6f; case DOG_QUEEN -> 1.3f; case PREDALIEN_QUEEN -> 1.7f; case SPIKER -> 1.6f; case WARDEN, PALATINE -> 1.5f; case K_QUEEN -> 1.5f; case CLONE_QUEEN -> 1.4f; case K_PRAETORIAN -> 1.35f; case K_FATALIS -> 1.6f; case K_WARRIOR -> 1.3f; case K_RAVAGER -> 1.35f; case K_CARRIER -> 1.2f; case K_RUNNER -> 0.8f; case WHITE_HYBRID -> 0.9f; case RED_QUEEN_MOTHER -> 1.9f; case RED_WARRIOR, RED_DRONE -> 1.05f; case BERSERKER -> 1.3f; case WHITE_KING -> 1.9f; case PATHOGEN_BRUTE -> 1.8f; case CRUSHER, BRUTE -> 1.7f; case KING, EMPRESS -> 1.6f; case BULL_ALIEN, NEWBORN -> 1.5f;
            case QUEEN, CHARGER -> 1.4f; case PRAETORIAN, MATRIARCH, PATHOGEN_QUEEN -> 1.3f; case BOILER -> 1.2f;
            case PATHOGEN_POPPER -> 0.6f; case RUNNER, PATHOGEN_RUNNER, PATHOGEN_STALKER -> 0.7f; case WORKER -> 0.6f; case IMP -> 0.7f; case WRAITH -> 0.8f; case PANTHER -> 0.75f; case BAT -> 0.65f; case SNATCHER -> 0.75f; case EXPLODER -> 0.85f; case DEACON -> 0.8f; case LURKER, PROWLER, STALKER -> 0.85f; case NEOMORPH, BURSTER -> 0.9f; default -> 1f; };
    }
    /** Temper 0..1: fast recovery, combo chaining, berserk below 40% hp (>=0.5), twitchy idle. */
    public float ferocity() {
        return switch (this) {
            case PREDALIEN, BERSERKER, RED_QUEEN_MOTHER -> 1f; case TRUE_KING, K_FATALIS -> 0.9f; case K_PRAETORIAN, K_QUEEN -> 0.6f; case K_DRONE -> 0.55f; case K_WARRIOR, WHITE_HYBRID -> 0.65f; case RED_WARRIOR, RED_DRONE -> 0.85f; case RAVAGER, NEOMORPH -> 0.9f; case RUNNER, K_RUNNER, PATHOGEN_RUNNER, NEWBORN -> 0.8f; case K_RAVAGER -> 0.95f; case BULL_ALIEN, CHARGER -> 0.7f;
            case GODZILLAMORPH -> 1f; case CHIMERA_QUEEN -> 0.9f; case STALKER, PROWLER, DEACON, KING, BONE_XENO, FROST_XENO, PATHOGEN_DRONE -> 0.6f; case VOID_XENO, HULK_XENO, WITHER_XENO, HOG_XENO -> 0.8f; case JUNGLE_XENO, HUSK_XENO -> 0.7f; case BLAST_XENO -> 0.7f; case BRUTE, QUEEN, PATHOGEN_BRUTE -> 0.5f; case QUEEN_MOTHER -> 0.45f; default -> 0.25f; };
    }
    public boolean red() { return id.startsWith("red_"); }
    public boolean kSeries() { return id.startsWith("k_"); }
    /** Roams cave biomes on its own instead of living in a hive. */
    public boolean wild() { return this == GODZILLAMORPH || this == CLONE_XENOMORPH || this == WHITE_HYBRID || this == WHITE_KING || this == NEWBORN || kSeries(); }
    /** Has an emissive overlay texture <id>_glow.png (pustules, acid pouches, seams...). */
    public boolean glows() {
        return switch (this) { case GODZILLAMORPH, CHIMERA_QUEEN, BLAST_XENO, VOID_XENO, FROST_XENO, BONE_XENO, WITHER_XENO, BLAZE_XENO, SHULKER_XENO, HUSK_XENO, HOG_XENO, FROZEN_XENO, JUNGLE_XENO, SPITTER, BOILER, BURSTER, BIOMORPH, IRRADIATED, SCORCHED, TITAN, EXPLODER, HARBINGER, SPIKER, K_WARRIOR, K_FATALIS, K_DRONE, K_PRAETORIAN, K_QUEEN, BULL_ALIEN, TRUE_KING, PATHOGEN_DRONE, PATHOGEN_RUNNER, PATHOGEN_BLIGHT, PATHOGEN_BRUTE, PATHOGEN_QUEEN, BERSERKER -> true; default -> false; };
    }
    /** The Mutant Monsters / Mutant More lineage (pulsing glow, ambient particles, oversized fists). */
    public boolean mutant() { return ordinal() >= HULK_XENO.ordinal() && ordinal() <= JUNGLE_XENO.ordinal() || this == CHIMERA_QUEEN; }
    /** Voice family: 0 classic hiss, 1 deep rumble, 2 shrill, 3 rattle, 4 whisper, 5 crackle, 6 aquatic clicks, 7 reptile hiss. */
    public int voice() {
        return switch (this) {
            case GODZILLAMORPH, HULK_XENO, HUSK_XENO, HOG_XENO, GORILLA_XENO, RHINO_XENO, GIANT_BURSTER, QUEEN_MOTHER, TITAN, TRUE_KING, BRUTE, PATHOGEN_BRUTE, CRUSHER, ABOMINATION, CHIMERA_QUEEN -> 1;
            case RUNNER, K_RUNNER, PATHOGEN_RUNNER, LARVA, JOCKEY_XENO, SNAKE_XENO, BAT, BURSTER, IMP, WORKER -> 2;
            case BONE_XENO, MANTIS_XENO, SCORPION_XENO, WITHER_XENO, NECROMORPH_XENO, SPIKER, PATHOGEN_POPPER -> 3;
            case VOID_XENO, SHULKER_XENO, FROST_XENO, FROZEN_XENO, SIREN, WRAITH, PATHOGEN_HUSK -> 4;
            case BLAZE_XENO, BLAST_XENO, SCORCHED, TERMINATOR_XENO, EXPLODER, BODYBURSTER -> 5;
            case DOLPHIN_XENO, SHARK_XENO, BELUGA_XENO, SWIMMER_XENO -> 6;
            case CROCODILE_XENO, SAURIAN_XENO, LIONWORM_XENO, JUNGLE_XENO, MULTIBURSTER, PATHOGEN_STALKER -> 7;
            default -> 0;
        };
    }
    /** Lives in water: swims, suffocates on land. */
    public boolean aquatic() { return this == DOLPHIN_XENO || this == SHARK_XENO || this == BELUGA_XENO || this == SWIMMER_XENO; }
    public boolean cloneStrain() { return id.startsWith("clone_"); }
    /** Hard, glossy cranium that gets the specular highlight layer. */
    public boolean glossy() { return !(this == NEOMORPH || this == NEWBORN || id.startsWith("pathogen") || this == HARBINGER || this == WHITE_HYBRID || this == WHITE_KING || this == PROTOMORPH); }
    /** Strength of the wet highlight: slick black hides shine, raw flesh glistens a little, bone, ash and fur stay dull. */
    public float sheen() {
        return switch (this) {
            case BONE_XENO, NECROMORPH_XENO, HUSK_XENO, HOG_XENO, PATHOGEN_HUSK -> 0.18f; case BLAZE_XENO, SCORCHED, WITHER_XENO, JUNGLE_XENO, WINTERBEAST -> 0.28f; case FROST_XENO, FROZEN_XENO, TERMINATOR_XENO, XENOBORG -> 0.95f;
            case CROCODILE_XENO, SNAKE_XENO, SAURIAN_XENO, LIONWORM_XENO, GODZILLAMORPH, SHULKER_XENO -> 0.45f; default -> glossy() ? 0.8f : 0.4f; };
    }
    /** How it hunts: hit and run, lie in wait, advance behind the crest, circle as a pack, or simply crush. */
    public enum Style { SKIRMISHER, LURKER, BULWARK, PACK, BRUTE }
    public Style style() {
        if (aquatic() || mutant() || hp >= 250) return Style.BRUTE;
        if (scale >= 1.25f && !attacks.contains(Attack.LAY) && (crest == 2 || crest == 3)) return Style.BULWARK;
        if (stance == 0 && scale <= 1.3f || speed >= 0.46f) return Style.SKIRMISHER;
        if (crest != 1 && (attacks.contains(Attack.DROP_STRIKE) || attacks.contains(Attack.SHADOW_STRIKE))) return Style.LURKER;
        return scale < 1.6f ? Style.PACK : Style.BRUTE;
    }
    /** Winged castes take to the air. */
    public boolean flyer() { return this == FLYING_QUEEN || this == VAMPIRIC_QUEEN || this == BAT; }
    /** Heat-resistant mesoskeleton (Berserker, Warden, Ravager); everything else burns. */
    public boolean fireproof() { return this == GODZILLAMORPH || this == BLAZE_XENO || this == WITHER_XENO || this == BERSERKER || this == WARDEN || this == RAVAGER || this == TRUE_KING || this == SCORCHED || this == TITAN || this == RHINO_XENO || this == ABOMINATION; }
}
