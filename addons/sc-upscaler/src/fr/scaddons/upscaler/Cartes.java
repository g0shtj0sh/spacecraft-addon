// SPDX-License-Identifier: MIT
package fr.scaddons.upscaler;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reconnaît une carte graphique d'après ses chaînes OpenGL et estime sa puissance. */
final class Cartes {

    enum Vitesse { INTEGREE, PETITE, CORRECTE, INCONNUE }

    record Carte(Vitesse vitesse, boolean rtx, boolean portable, int puissance) {}

    /*
     * HYPOTHÈSE NON MESURÉE : nombre de pixels dessinés par GFLOPS qu'une carte tient
     * à 60 images/s dans Minecraft avec un shader. Choisi pour qu'une RTX 3060 de bureau
     * dessine environ 0,67 de chaque côté en 1920x1080. À remplacer par des mesures.
     */
    private static final double PIXELS_PAR_GFLOPS_A_60_IPS = 98.0;

    /* Choix, lui aussi non mesuré : sur batterie, la carte bride sa fréquence. */
    private static final double BUDGET_SUR_BATTERIE = 0.6;

    /*
     * Critère PETITE / CORRECTE (cartes à part) : indice = GFLOPS x rendement de l'architecture.
     * CORRECTE si indice >= SEUIL_CORRECTE. Les GFLOPS ne se comparent pas d'une génération
     * à l'autre (calculs doublés depuis Ampere et RDNA 3), d'où le rendement. Les architectures
     * anciennes (Kepler, GCN 1 à 3), mal suivies par les pilotes, restent PETITE.
     */
    private static final double SEUIL_CORRECTE = 3800;

    private enum Arch {
        ANCIENNE(0), MAXWELL(1.15), PASCAL(1.0), TURING(1.25), AMPERE_ET_SUIVANTES(0.8),
        POLARIS_VEGA(0.75), RDNA_1_2(1.0), RDNA_3_4(0.6), ALCHEMIST(0.6), BATTLEMAGE(0.8);

        final double rendement;

        Arch(double rendement) { this.rendement = rendement; }
    }

    /* Une ligne de table : GFLOPS de bureau et portable, 0 si la version n'existe pas. */
    private record Modele(Arch arch, int bureau, int portable) {}

    private static final Map<String, Modele> NVIDIA = new HashMap<>();
    private static final Map<String, Modele> AMD = new HashMap<>();
    private static final Map<String, Modele> ARC = new HashMap<>();
    private static final Map<String, Integer> INTEGREES = new HashMap<>();

    /* Format : modèle=bureau/portable, séparés par des virgules. */
    private static void table(Map<String, Modele> cible, Arch arch, String lignes) {
        for (String ligne : lignes.strip().split("\\s*[,\\n]\\s*")) {
            if (ligne.isEmpty()) continue;
            String[] p = ligne.split("[=/]");
            cible.put(p[0].strip(), new Modele(arch, Integer.parseInt(p[1].strip()), Integer.parseInt(p[2].strip())));
        }
    }

    private static void integrees(String lignes) {
        for (String ligne : lignes.strip().split("\\s*[,\\n]\\s*")) {
            if (ligne.isEmpty()) continue;
            String[] p = ligne.split("=");
            INTEGREES.put(p[0].strip(), Integer.parseInt(p[1].strip()));
        }
    }

    static {
        // NVIDIA, Kepler (GTX 600 et 700, sommaire)
        table(NVIDIA, Arch.ANCIENNE, """
            gt 610=155/0, gt 620=268/0, gt 630=311/0, gt 640=692/0, gtx 650=812/0, gtx 650 ti=1425/0,
            gtx 650 ti boost=1505/0, gtx 660=1881/0, gtx 660 ti=2459/0, gtx 670=2459/0, gtx 680=3090/0,
            gtx 690=5621/0, gt 710=300/0, gt 720=306/0, gt 730=300/0, gt 740=762/0, gtx 760=2258/0,
            gtx 770=3213/0, gtx 780=3977/0, gtx 780 ti=5040/0, gtx titan=4494/0, gtx titan black=5120/0,
            gt 630m=0/300, gt 640m=0/480, gt 650m=0/600, gtx 660m=0/730, gtx 670m=0/830, gtx 670mx=0/1180,
            gtx 680m=0/1930, gtx 680mx=0/2200, gtx 765m=0/1300, gt 740m=0/700, gt 750m=0/730, gtx 760m=0/1100, gtx 770m=0/1530, gtx 780m=0/2450
            """);
        table(NVIDIA, Arch.MAXWELL, """
            gtx 745=793/0, gtx 750=1044/0, gtx 750 ti=1306/0, gtx 950=1573/0, gtx 960=2308/0, gtx 970=3494/0,
            gtx 980=4616/0, gtx 980 ti=5632/0, gtx titan x=6144/0, 840m=0/790, gtx 850m=0/1120,
            gtx 860m=0/1390, gtx 870m=0/2600, gtx 880m=0/3100, 920mx=0/450, 930m=0/700, 930mx=0/720,
            940m=0/820, 940mx=0/900, gtx 950m=0/1170, gtx 960m=0/1400, gtx 965m=0/1900, gtx 970m=0/2360,
            gtx 980m=0/3190, mx110=0/500, mx130=0/860,
            quadro m2000=1812/0, quadro m4000=2662/0, quadro m5000=4300/0, quadro m6000=6070/0,
            quadro m1000m=0/1017, quadro m2000m=0/1400, quadro m1200=0/1400, quadro m2200=0/2100
            """);
        table(NVIDIA, Arch.PASCAL, """
            gt 1010=600/0, gt 1030=884/0, gtx 1050=1733/1650, gtx 1050 ti=1983/1900,
            gtx 1060=3470/3600, gtx 1060 3gb=3470/3400, gtx 1060 6gb=3855/3600,
            gtx 1070=5783/5500, gtx 1070 ti=7816/0, gtx 1080=8228/7900, gtx 1080 ti=10616/0,
            titan x=10157/0, titan xp=10790/0,
            mx150=0/1100, mx230=0/800, mx250=0/1150, mx330=0/1200, mx350=0/1800,
            quadro p400=641/0, quadro p600=1195/1200, quadro p620=1490/0, quadro p1000=1894/1600,
            quadro p2000=3010/2400, quadro p2200=3822/0, quadro p4000=5300/4400, quadro p5000=8873/6200,
            quadro p6000=10882/0, quadro p500=0/750, quadro p3000=0/3100, quadro p3200=0/5500,
            quadro p4200=0/6800, quadro p5200=0/7600
            """);
        table(NVIDIA, Arch.TURING, """
            gtx 1630=1782/0, gtx 1650=2661/2500, gtx 1650 ti=0/2900, gtx 1650 super=3917/0,
            gtx 1660=4308/4000, gtx 1660 super=4308/0, gtx 1660 ti=4608/4500, mx450=0/1900, mx550=0/2100,
            rtx 2060=5242/4600, rtx 2060 super=6397/0, rtx 2070=6497/5500, rtx 2070 super=8218/7000,
            rtx 2080=8920/6900, rtx 2080 super=10138/7200, rtx 2080 ti=11750/0, titan rtx=12442/0,
            t400=1090/0, t600=1700/1500, t1000=2500/2400, t500=0/2800, t550=0/3000, t1200=0/3400,
            quadro t1000=2500/2400, quadro t2000=3500/3000,
            quadro rtx 3000=0/5600, quadro rtx 4000=7119/7000, quadro rtx 5000=11150/8300,
            quadro rtx 6000=16310/12000, quadro rtx 8000=16310/0
            """);
        // Ampere, Ada, Blackwell (RTX 2050 et MX570 sont des puces Ampere)
        table(NVIDIA, Arch.AMPERE_ET_SUIVANTES, """
            rtx 2050=0/3500, mx570=0/3500,
            rtx 3050=4802/3900, rtx 3050 6gb=4802/3900, rtx 3050 8gb=7946/3900, rtx 3050 ti=0/4500,
            rtx 3060=9462/8000, rtx 3060 ti=13716/0, rtx 3070=17664/10500, rtx 3070 ti=19354/11500,
            rtx 3080=25068/13000, rtx 3080 ti=27955/14000, rtx 3090=29284/0, rtx 3090 ti=33546/0,
            rtx 4050=0/7000, rtx 4060=11244/9000, rtx 4060 ti=20106/0, rtx 4070=22610/11000,
            rtx 4070 super=28385/0, rtx 4070 ti=35482/0, rtx 4070 ti super=39537/0, rtx 4080=42900/18000,
            rtx 4080 super=47002/0, rtx 4090=73236/24000, rtx 4090 d=66540/0,
            rtx 5050=11863/9000, rtx 5060=17510/11000, rtx 5060 ti=22183/0, rtx 5070=28430/13000,
            rtx 5070 ti=41126/17000, rtx 5080=49352/23000, rtx 5090=87780/32000,
            rtx 5090 d=87780/0, rtx 5090 d v2=87780/0,
            rtx a400=2706/0, rtx a500=0/4500, rtx a1000=6737/4600, rtx a2000=7987/6500, rtx a3000=0/9000,
            rtx a4000=19170/12000, rtx a4500=23660/14000, rtx a5000=27770/16000, rtx a5500=34100/18000,
            rtx a6000=38710/0,
            rtx 500 ada=0/8000, rtx 1000 ada=0/9000, rtx 2000 ada=12000/10000, rtx 3000 ada=0/12000,
            rtx 3500 ada=0/14000, rtx 4000 sff ada=19230/0, rtx 4000 ada=26730/18000,
            rtx 4500 ada=39630/0, rtx 5000 ada=65280/28000, rtx 5880 ada=69270/0, rtx 6000 ada=91060/0,
            rtx pro 500 blackwell=0/8000, rtx pro 1000 blackwell=0/10000, rtx pro 2000 blackwell=17030/9600,
            rtx pro 3000 blackwell=0/13000, rtx pro 4000 blackwell=46900/18000,
            rtx pro 4500 blackwell=54940/0, rtx pro 5000 blackwell=73690/25000, rtx pro 6000 blackwell=110000/0
            """);

        // AMD ancien (HD 7000, R7, R9)
        table(AMD, Arch.ANCIENNE, """
            hd 7750=819/0, hd 7770=1280/0, hd 7850=1761/0, hd 7870=2560/0, hd 7950=2870/0, hd 7970=3789/0,
            hd 7850m=0/800, r7 240=467/0, r7 250=768/0, r7 250x=1280/0, r7 260=1536/0, r7 260x=1971/0,
            r7 265=1843/0, r9 270=2304/0, r9 270x=2560/0, r9 280=2964/0, r9 280x=3481/0, r9 285=3290/0,
            r9 290=4848/0, r9 290x=5632/0, r7 350=768/0, r7 360=1612/0, r7 370=1996/0, r9 370=1945/0,
            r9 380=3290/0, r9 380x=3973/0, r9 390=5120/0, r9 390x=5913/0, r9 fury=7168/0, r9 nano=8192/0,
            r9 fury x=8601/0, r5 m330=0/659, r7 m260=0/550, r7 m360=0/860, r9 m370x=0/1020, r9 m380=0/1150
            """);
        table(AMD, Arch.POLARIS_VEGA, """
            rx 460=1953/1850, rx 470d=3319/0, rx 470=3793/0, rx 480=5161/0, rx 540=1150/1100, rx 550=1126/1100,
            rx 550x=1126/1100, rx 560=1953/1850, rx 560x=1953/1850, rx 560 xt=3487/0, rx 570=4784/0,
            rx 570x=4784/0, rx 580=5792/4900, rx 580x=5792/4900, rx 580 2048sp=4784/0, rx 590=6769/0,
            rx 590 gme=5792/0, rx 640=1385/1300, rx vega 56=8286/0, rx vega 64=10215/0, rx vega=8286/0,
            vega10=8286/0, vii=10752/0
            """);
        table(AMD, Arch.RDNA_1_2, """
            rx 5300=3737/0, rx 5300 xt=4703/0, rx 5500=4703/0, rx 5500 xt=4835/0, rx 5600=5632/0,
            rx 5600 xt=6336/0, rx 5700=6751/0, rx 5700 xt=8218/0,
            rx 5300m=0/2800, rx 5500m=0/3600, rx 5600m=0/4700, rx 5700m=0/6300,
            rx 6300=1536/0, rx 6400=2954/0, rx 6500 xt=4731/0, rx 6600=5828/0, rx 6600 xt=8061/0,
            rx 6650 xt=8417/0, rx 6700=8944/0, rx 6700 xt=11884/0, rx 6750 gre=8944/0, rx 6750 xt=11884/0,
            rx 6800=13056/0, rx 6800 xt=16819/0, rx 6900 xt=18688/0, rx 6950 xt=19354/0,
            rx 6300m=0/2200, rx 6450m=0/2600, rx 6500m=0/3500, rx 6550s=0/3500, rx 6550m=0/4000,
            rx 6600s=0/5000, rx 6600m=0/5500, rx 6700s=0/5300, rx 6650m=0/6000, rx 6650m xt=0/6500,
            rx 6700m=0/7500, rx 6800s=0/6500, rx 6800m=0/9500, rx 6850m xt=0/10500
            """);
        table(AMD, Arch.RDNA_3_4, """
            rx 7400=7880/0, rx 7600=14090/0, rx 7600 xt=14090/0, rx 7650 gre=14090/0, rx 7700=19470/0,
            rx 7700 xt=26270/0, rx 7800 xt=27640/0, rx 7900 gre=27640/0, rx 7900 xt=32260/0, rx 7900 xtx=46690/0,
            rx 7600s=0/10000, rx 7600m=0/10500, rx 7600m xt=0/12000, rx 7700s=0/11000, rx 7800m=0/22000,
            rx 7900m=0/26000,
            rx 9060=12190/0, rx 9060 xt=20720/0, rx 9070 gre=27030/0, rx 9070=29670/0, rx 9070 xt=39320/0
            """);

        // Intel Arc à part
        table(ARC, Arch.ALCHEMIST, """
            a310=3070/0, a380=4100/0, a580=10400/0, a750=14700/0, a770=17200/0,
            a350m=0/1770, a370m=0/3170, a530m=0/3500, a550m=0/3700, a570m=0/4500, a730m=0/6750, a770m=0/13500
            """);
        table(ARC, Arch.BATTLEMAGE, "b570=11500/0, b580=13700/0");

        // Puces intégrées : AMD, puis Intel, puis Apple
        integrees("""
            vega 3=420, rx vega 3=420, rx vega 6=920, rx vega 8=1200, vega 6=920, vega 7=1400, vega 8=1200, vega 9=1500, vega 10=1600, vega 11=1800,
            rx vega 10=1600, rx vega 11=1900, 610m=480, 660m=1450, 680m=3400, 740m=1300, 760m=2900,
            780m=4100, 840m=1400, 860m=3000, 880m=4400, 890m=5900, 8050s=11000, 8060s=14000,
            graphics=0, r2 graphics=0, r3 graphics=0, r4 graphics=0, r5 graphics=0, r6 graphics=0,
            r7 graphics=0, raven=0, raven2=0, picasso=0, renoir=0, lucienne=0, cezanne=0, barcelo=0,
            rembrandt=0, phoenix=0, raphael=0, mendocino=0,
            hd graphics 2500=110, hd graphics 3000=260, hd graphics 4000=330, hd graphics 4400=350,
            hd graphics 4600=400, hd graphics 5500=360, hd graphics 520=400, hd graphics 530=420,
            hd graphics 620=420, uhd graphics 600=150, uhd graphics 605=200, uhd graphics 610=200,
            uhd graphics 615=360, uhd graphics 620=420, uhd graphics 630=460, uhd graphics 730=550,
            uhd graphics 750=750, uhd graphics 770=750, iris xe graphics=2000, iris plus graphics 640=800,
            iris plus graphics 655=800, arc 130v=3600, arc 140v=4000, arc 130t=4000, arc 140t=4700,
            arc pro 130t=4000, arc pro 140t=4700,
            apple m1=2600, apple m1 pro=5200, apple m1 max=10400, apple m1 ultra=20800,
            apple m2=3600, apple m2 pro=6800, apple m2 max=13600, apple m2 ultra=27200,
            apple m3=4100, apple m3 pro=6400, apple m3 max=14100, apple m3 ultra=28200,
            apple m4=4600, apple m4 pro=9200, apple m4 max=18400
            """);
    }

    private static final Pattern PARENTHESES = Pattern.compile("\\(([^()]*)\\)");
    private static final Pattern GIGAS = Pattern.compile("\\b(\\d{1,3}) ?gb\\b");
    private static final Pattern ENVELOPPE = Pattern.compile("^(?:d3d12|zink(?: vulkan [0-9.]+)?) ?\\((.*)\\)$");
    private static final Pattern PUCE_APU = Pattern.compile(
            "raven|picasso|renoir|lucienne|cezanne|barcelo|rembrandt|yellow_carp|phoenix|raphael|mendocino"
            + "|gfx90c|gfx103[567]|gfx1103|gfx115[0-3]");

    private Cartes() {}

    /** Lit GL_RENDERER et GL_VENDOR ; memoireMo vaut 0 si inconnue. */
    static Carte lire(String renderer, String vendor, int memoireMo) {
        String nom = propre(renderer);
        String fabricant = propre(vendor);

        // Rendu logiciel : aucune carte ne travaille
        for (String logiciel : List.of("llvmpipe", "softpipe", "swiftshader", "swrast",
                "software rasterizer", "microsoft basic render", "gdi generic")) {
            if (nom.contains(logiciel)) return integree(0, false);
        }
        nom = nom.replaceFirst("^gallium [0-9.]+ on ", "");
        Matcher enveloppe = ENVELOPPE.matcher(nom);
        if (enveloppe.matches()) nom = enveloppe.group(1);

        // Steam Deck (LCD et OLED)
        if (nom.contains("vangogh") || nom.contains("custom gpu 0405") || nom.contains("custom gpu 0932")) {
            return integree(1600, true);
        }

        // La mémoire écrite dans le nom passe avant celle mesurée
        Matcher g = GIGAS.matcher(nom);
        int gigas = g.find() ? Integer.parseInt(g.group(1)) : Math.round(Math.max(0, memoireMo) / 1024f);

        // Retire les parenthèses (pilote, puce, versions) en les gardant de côté
        StringBuilder details = new StringBuilder();
        for (Matcher m = PARENTHESES.matcher(nom); m.find(); m = PARENTHESES.matcher(nom)) {
            details.append(m.group(1)).append(' ');
            nom = nom.substring(0, m.start()) + " " + nom.substring(m.end());
        }
        nom = nom.replaceAll("/(pci|agp|sse).*", "");
        nom = GIGAS.matcher(nom).replaceAll(" ");
        // Version de bureau malgré son nom "Max-Q"
        nom = nom.replace(" max-q workstation edition", "");

        String sansMarque = nom.replaceAll("\\b(with max-q design|max-q|laptop gpu|laptop|mobile)\\b", " ");
        boolean portable = !sansMarque.equals(nom);
        nom = espaces(sansMarque);

        if (nom.startsWith("apple ")) {
            Integer p = INTEGREES.get(nom);
            return p != null || nom.matches("apple (m\\d+( pro| max| ultra)?|gpu)")
                    ? integree(p == null ? 0 : p, false) : inconnue(false, portable);
        }
        if (nom.contains("intel")) return intel(nom, details.toString(), portable);
        if (nom.matches(".*\\b(radeon|amd)\\b.*") || nom.startsWith("ati ")) {
            return amd(nom, details.toString(), portable);
        }
        if (nom.matches(".*\\b(nvidia|geforce|quadro)\\b.*") || nom.matches("(rtx|gtx) .*")
                || fabricant.contains("nvidia")) {
            return nvidia(nom, portable, gigas);
        }
        return inconnue(false, portable);
    }

    private static Carte nvidia(String nom, boolean portable, int gigas) {
        boolean rtx = nom.matches(".*\\brtx\\b.*");
        String cle = espaces(nom.replaceAll("\\b(nvidia|geforce|generation|workstation edition|gpu)\\b", " "));
        Modele m = gigas > 0 ? NVIDIA.get(cle + " " + gigas + "gb") : null;
        if (m == null) m = NVIDIA.get(cle);
        return carte(m, rtx, portable);
    }

    private static Carte amd(String nom, String details, boolean portable) {
        String cle = espaces(nom.replaceAll("\\b(amd|ati|radeon|series|processor)\\b", " ").replaceAll("\\brx(?=\\d)", "rx "));

        // Mesa réunit parfois plusieurs modèles : "rx 6700/6700 xt / 6800m"
        if (cle.startsWith("rx ") && cle.contains("/")) return groupe(cle, portable);

        // "Radeon Graphics" désigne aussi des cartes récentes sous Linux : la puce tranche
        if (cle.equals("graphics") && details.matches(".*(radeonsi|llvm|drm|aco).*")
                && !PUCE_APU.matcher(details).find()) {
            return inconnue(false, portable);
        }
        Modele m = AMD.get(cle);
        Integer p = INTEGREES.get(cle);
        if (m == null && p == null && cle.endsWith(" graphics")) {
            cle = cle.substring(0, cle.length() - " graphics".length());
            m = AMD.get(cle);
            p = INTEGREES.get(cle);
        }
        // Les clés Intel et Apple de la table ne valent pas pour AMD
        if (m == null && p != null && !cle.startsWith("hd ") && !cle.startsWith("uhd ")
                && !cle.startsWith("iris") && !cle.startsWith("arc")) {
            return integree(p, false);
        }
        return carte(m, false, portable);
    }

    /* Tous les modèles cités doivent être connus et de même vitesse ; on garde le plus faible. */
    private static Carte groupe(String cle, boolean portable) {
        Carte plusFaible = null;
        boolean tousPortables = true;
        for (String partie : cle.split("/")) {
            String un = partie.strip();
            if (!un.startsWith("rx ")) un = "rx " + un;
            Carte c = carte(AMD.get(un), false, portable);
            if (c.vitesse() == Vitesse.INCONNUE || plusFaible != null && plusFaible.vitesse() != c.vitesse()) {
                return inconnue(false, portable);
            }
            tousPortables &= c.portable();
            if (plusFaible == null || c.puissance() < plusFaible.puissance()) plusFaible = c;
        }
        if (plusFaible == null) return inconnue(false, portable);
        return new Carte(plusFaible.vitesse(), false, tousPortables, plusFaible.puissance());
    }

    private static Carte intel(String nom, String details, boolean portable) {
        String cle = espaces(nom.replaceAll("\\b(mesa|dri|intel|corporation|gpu)\\b", " "));
        boolean puceAPart = details.matches(".*\\b(dg1|dg2|bmg)\\b.*");

        Matcher arc = Pattern.compile("arc ([ab]\\d{3}m?)(?: lp)?(?: graphics)?").matcher(cle);
        if (arc.matches()) return carte(ARC.get(arc.group(1)), false, portable);
        if (cle.equals("iris xe max graphics")) return new Carte(Vitesse.PETITE, false, portable, 2400);

        Integer p = INTEGREES.get(cle);
        if (p != null && !cle.startsWith("apple") && !cle.equals("graphics")) return integree(p, false);
        // Familles toujours intégrées, numéro connu ou non
        if (cle.matches("(u?hd graphics|iris)\\b.*")) return integree(0, false);
        // Noms sans modèle : une puce à part récente peut s'annoncer ainsi
        if (cle.matches("(xe |arc )?graphics( family)?") && !puceAPart) return integree(0, false);
        return inconnue(false, portable);
    }

    private static Carte carte(Modele m, boolean rtx, boolean marquePortable) {
        if (m == null) return inconnue(rtx, marquePortable);
        boolean portable = marquePortable || m.bureau() == 0;
        int puissance = portable ? m.portable() : m.bureau();
        // Version portable demandée mais absente de la table : on ne devine pas
        if (puissance == 0) return inconnue(rtx, portable);
        Vitesse v = puissance * m.arch().rendement >= SEUIL_CORRECTE ? Vitesse.CORRECTE : Vitesse.PETITE;
        return new Carte(v, rtx, portable, puissance);
    }

    private static Carte integree(int puissance, boolean portable) {
        return new Carte(Vitesse.INTEGREE, false, portable, puissance);
    }

    private static Carte inconnue(boolean rtx, boolean portable) {
        return new Carte(Vitesse.INCONNUE, rtx, portable, 0);
    }

    private static String propre(String s) {
        if (s == null) return "";
        return espaces(s.toLowerCase(Locale.ROOT).replace('\u00a0', ' ')
                .replace("(r)", " ").replace("(tm)", " ").replace("\u00ae", " ").replace("\u2122", " "));
    }

    private static String espaces(String s) {
        return s.replaceAll("\\s+", " ").strip();
    }

    /**
     * Part de chaque côté de l'image à dessiner (0,5 à 1), pour une RTX avec DLSS.
     * La charge suit le nombre de pixels, donc le côté suit la racine carrée du budget.
     * Ne tient pas compte d'un plancher de lignes.
     */
    static double partDessinee(Carte carte, int largeur, int hauteur, boolean batterie) {
        if (carte == null || carte.puissance() <= 0) return 0.5;
        double budget = carte.puissance() * PIXELS_PAR_GFLOPS_A_60_IPS * (batterie ? BUDGET_SUR_BATTERIE : 1.0);
        double image = (double) Math.max(1, largeur) * Math.max(1, hauteur);
        return Math.clamp(Math.sqrt(budget / image), 0.5, 1.0);
    }
}
