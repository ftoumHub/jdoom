package dev.hellftoum.jdoom.ui;

import java.util.List;

/**
 * Textes du jeu (d_englsh.h), en français. Les textes de fin d'épisode et les messages pour
 * quitter sont traduits de ceux de Freedoom (lump DEHACKED de freedoom1.wad, licence BSD).
 * La police STCFN n'a ni minuscules ni accents : on écrit en majuscules, sans accents.
 */
public final class Texts {

    private Texts() { }

    public static final String E1TEXT = """
        ENFIN LIBRE, LOIN DE CET AFFREUX POSTE !
        MAIS VOUS ETES TOUJOURS COINCE SUR CE
        CAILLOU, AVEC L'AGM ET SES MONSTRUEUSES
        "EXPERIENCES". MIEUX VAUT NE PAS PENSER
        A CE QU'ILS VOULAIENT FAIRE DE VOUS...

        POUR RENTRER SUR TERRE, IL VOUS FAUT
        UN VAISSEAU. VOTRE MEILLEURE CHANCE :
        LE COMPLEXE OU ILS VOUS ONT AMENE EN
        ARRIVANT. OU ILS VOUS ONT DONNE VOS
        POUVOIRS. OU LE CAUCHEMAR A COMMENCE...

        ET C'EST LE MOMENT QUE CHOISIT LE
        TELEPORTEUR POUR VOUS DEPOUILLER DE
        VOTRE EQUIPEMENT, JUSTE AVANT L'ASSAUT
        DES LABORATOIRES MILITAIRES.""";

    public static final String E2TEXT = """
        LES BRUTES COLOSSALES S'EFFONDRENT ET
        TOMBENT EN MORCEAUX. LE SPATIOPORT
        EST A VOUS.

        MAIS PAS DE VAISSEAU : LA BAIE DE
        LANCEMENT EST VIDE, A PART UN ENORME
        TELEPORTEUR. PEU DE MATIERE INERTE,
        DESTINATION FIXE.

        SANS DOUTE LE NOUVEAU PORT DE L'AGM
        DANS CET AMAS D'ETOILES PERDU. ILS VOUS
        DOIVENT BIEN CA : APRES TOUT, LA
        PIRATERIE, C'EST DE LA JUSTICE MAISON.

        VOUS MONTEZ SUR LA PLATEFORME ET VOUS
        DISPARAISSEZ. PROCHAIN ARRET : HORIZON.""";

    public static final String E3TEXT = """
        L'ABOMINATION EXPLOSE ET S'EVANOUIT.
        MAIS QU'EST-CE QUE C'ETAIT, BON SANG ?

        L'OMBRE TOMBE SUR CE ROCHER ROUGE ET
        VOUS COMPRENEZ QUE VOUS Y ETES PIEGE.
        UN PORTAIL S'OUVRE, IGNORANT TOUT
        DE LA MORT DE SON MAITRE.

        DE L'AUTRE COTE, UNE PETITE VILLE.
        VOUS LACHEZ VOS ARMES ET VOUS PASSEZ,
        LAISSANT L'AGM ET SES HORREURS
        DERRIERE VOUS.

        PERSONNE NE SAURA QUI LES A SAUVES.
        PERSONNE NE SAURA CE QUI S'EST PASSE.
        PERSONNE NE VOUS RETROUVERA JAMAIS.""";

    public static final String E4TEXT = """
        DES TIRS DE COUVERTURE RESONNENT ALORS
        QUE LES DERNIERS SURVIVANTS FUIENT LE
        VAISSEAU. LE DECOLLAGE EST LANCE : VOUS
        TUER MAINTENANT NE LEUR VAUDRAIT QU'UNE
        LENTE AGONIE A LA DERIVE DANS L'ESPACE.

        CINQUANTE-NEUF. CINQUANTE-HUIT...
        VOUS VOUS ENFONCEZ DANS LE SIEGE DU
        PILOTE, BERCE PAR LA VOIX D'UN CHOEUR
        D'ANGES AUTOMATIQUE QUI VOUS ARRACHE
        A CE MAUDIT ROCHER.

        LE VAISSEAU S'EVEILLE EN GRONDANT ET
        DECOLLE. VOUS PENSEZ A LA TERRE. AVEC
        L'EPIDEMIE SUR LES BRAS, L'AGM NE VOUS
        CHERCHERA PAS TOUT DE SUITE.
        DESTINATION : LA TERRE !""";

    /** Texte de fin de l'épisode 1 à 4. */
    public static String episodeEnd(int episode) {
        return switch (episode) {
            case 1 -> E1TEXT;
            case 2 -> E2TEXT;
            case 3 -> E3TEXT;
            default -> E4TEXT;
        };
    }

    public static final String NIGHTMARE = """
        CE JEU N'EST PAS FAIT POUR ETRE
        GAGNE A CE NIVEAU DE DIFFICULTE.

        DECONSEILLE, SAUF SI VOUS ETES
        VRAIMENT TRES FORT - OU QUE VOUS
        VOUS ENNUYEZ.

        (APPUYEZ SUR Y POUR CONFIRMER)""";

    public static final String ENDGAME = """
        VOULEZ-VOUS VRAIMENT ARRETER
        LA PARTIE ?

        (APPUYEZ SUR Y OU N)""";

    public static final String SAVEDEAD = """
        VOUS NE POUVEZ PAS SAUVEGARDER
        SANS PARTIE EN COURS !

        (APPUYEZ SUR UNE TOUCHE)""";

    /** QSPROMPT : %s est le nom de la sauvegarde rapide. */
    public static final String QSPROMPT = """
        ECRASER LA SAUVEGARDE RAPIDE

        '%s' ?

        (APPUYEZ SUR Y OU N)""";

    public static final String QLPROMPT = """
        CHARGER LA SAUVEGARDE RAPIDE

        '%s' ?

        (APPUYEZ SUR Y OU N)""";

    public static final String QSAVESPOT = """
        AUCUN EMPLACEMENT DE SAUVEGARDE
        RAPIDE CHOISI POUR L'INSTANT !

        (APPUYEZ SUR UNE TOUCHE)""";

    /** Échec du chargement : %s est la raison. */
    public static final String LOADFAILED = """
        CHARGEMENT IMPOSSIBLE :
        %s

        (APPUYEZ SUR UNE TOUCHE)""";

    public static final String EMPTYSTRING = "EMPLACEMENT VIDE";
    public static final String GGSAVED = "PARTIE SAUVEGARDEE.";
    public static final String SAVEFAILED = "SAUVEGARDE IMPOSSIBLE !";

    public static final String DETAILHI = "HAUTE RESOLUTION (640X400)";
    public static final String DETAILLO = "BASSE RESOLUTION (320X200)";

    public static final String MSGOFF = "MESSAGES DESACTIVES";
    public static final String MSGON = "MESSAGES ACTIVES";
    /** GAMMALVL0 à GAMMALVL4 (d_englsh.h). */
    public static final String[] GAMMALVL = {"CORRECTION GAMMA DESACTIVEE", "CORRECTION GAMMA NIVEAU 1",
        "CORRECTION GAMMA NIVEAU 2", "CORRECTION GAMMA NIVEAU 3", "CORRECTION GAMMA NIVEAU 4"};

    /** DOSY : la ligne ajoutée sous chaque message pour quitter. */
    public static final String DOSY = "(APPUYEZ SUR Y POUR QUITTER.)";

    /** Messages pour quitter (QUITMSG de Freedoom), tirés au sort. */
    public static final List<String> QUIT = List.of(
        "LES INVESTISSEURS DE L'AGM PREPARENT\nUN CAUCHEMAR ENCORE PIRE.\nAPPUYEZ SUR Y SI CA VOUS EST EGAL.",
        "IL RESTE DU TRAVAIL, CAMARADE.\nVOULEZ-VOUS VRAIMENT QUITTER ?",
        "APPUYEZ SUR N POUR CONTINUER\nA ANEANTIR DES ALIENS.\nAPPUYEZ SUR Y POUR VOUS RENDRE.",
        "SI VOUS PARTEZ MAINTENANT,\nC'EST FINI.",
        "SI VOUS ABANDONNEZ, CE COMBAT\nNE FINIRA JAMAIS. NOUS AVONS\nENCORE BESOIN DE VOUS.",
        "ILS NE SE REPOSERONT JAMAIS.\nET VOUS ?",
        "VOTRE VENGEANCE N'EST PAS ASSOUVIE.\nVOULEZ-VOUS VRAIMENT QUITTER ?",
        "NE QUITTEZ PAS !\nLES MONSTRES VOUS TUERONT\nPENDANT VOTRE SOMMEIL.");
}
