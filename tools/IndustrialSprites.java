import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import javax.imageio.ImageIO;

/** Standalone 16px sprite source for the 0.2 industrial set. Run from the repository root with Java 21. */
class IndustrialSprites {
    static final Path ROOT = Path.of("src/main/resources/assets/mekenthalpy/textures");
    static final String METAL = "4f322b 1e242c c07842 ffe192 657376 899797 915039 e2a452 adb9b6 dae1d9 4a5458 323b40 20282d";
    static final String[] POWDER = {
        "................","................","................","................",
        ".......A........","...B.....BC.....",".......BAB......","......BADAE.....",
        "....EBADAAAC....","....ADAABDBAE...","..CBAABAAAEBEC..",".CAAEBADBABEEC..",
        "..CEBBABBEECF...","...CCEEECCF..E..","..E...FF........","................"};

    static void paint(BufferedImage image, String[] rows, String palette, int x, int y) {
        String[] colors = palette.split(" ");
        for (int i=0; i<rows.length; i++) {
            for (int j=0; j<rows[i].length(); j++) {
                char ch = rows[i].charAt(j);
                if (ch != '.') image.setRGB(x+j, y+i, 0xff000000 | Integer.parseInt(colors[ch-'A'],16));
            }
        }
    }
    static BufferedImage sprite(String[] rows, String palette) {
        var image = new BufferedImage(16,16,BufferedImage.TYPE_INT_ARGB);
        paint(image,rows,palette,0,0);
        return image;
    }
    static void write(String id, BufferedImage image) throws Exception {
        Path path = ROOT.resolve(id+".png");
        Files.createDirectories(path.getParent());
        ImageIO.write(image,"png",path.toFile());
    }
    static void part(String name, String colors, String pattern) throws Exception {
        var image = ImageIO.read(ROOT.resolve("item/machine_speed_augment.png").toFile());
        for (int y = 5; y <= 11; y++) {
            for (int x = 4; x <= 12; x++) {
                image.setRGB(x, y, x == 4 || x == 12 || y == 5 || y == 11 ? 0xff323b40 : 0xff20282d);
            }
        }
        String[] lines = pattern.split("/");
        if (lines.length!=7) throw new IllegalArgumentException(name);
        for(String line : lines) if (line.length()!=8) throw new IllegalArgumentException(name+" "+line);
        paint(image,lines,colors,4,5);
        write("item/"+name,image);
    }
    static void icon(String name, String colors, int x, int y, String... rows) throws Exception {
        var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        paint(image, rows, colors, x, y);
        write("item/" + name, image);
    }

    static void handTools() throws Exception {
        // The existing drill, saw and reservoir supply the steel, glass, copper
        // and teal. Each tool has its own working end and grip at inventory scale.
        String alloy = "20282d 344047 4f5e61 6d7b7e 8e9a9b bbc7c3 e8ebe0 3d8085 58a4a5 87d2ca b86a45 ecab74";
        icon("flux_transfuser", alloy, 0, 0,
              "............KA..", "...........KLA..", "..........ELKA..", "........AEC..KA.",
              ".......ADFA.KLA.", "......ADDCAEKK..", ".....AEIIEEDA...", "....AEIJIDEA....",
              "...ACEEECEA.....", "...ACICBBA......", "..ADIIABA.......", ".ADEIABA........",
              "ADDEABA.........", "ABCBBA..........", ".ABBA...........", "..AA............");
        icon("fluivac", alloy, 0, 0,
              "..........AAAA..", ".........AFEEA..", "........AEDEEA..", ".......ACABBA...",
              ".....AABCA......", "....AHIJJHA.....", "...AHEJJIICA....", "..AHEIIIIHCA....",
              "..ACHIIIHHCA....", "..ACEEEDDCA.....", "...ABCCCKLBA....", "....ACKKAABA....",
              "....ACBA..ACA...", "...ACBA....AA...", "...ABA..........", "....A...........");
        icon("flux_chiller", alloy, 0, 0,
              ".............FA.", ".........AA..EA.", "........AJIAAEA.", ".......AJJIAEA..",
              "......ACJIHEDAA.", ".....AEHEHCEFA..", "....AEJJIHEFA...", "...ACEIHHCEEAA..",
              "..ACCDEECEEA....", "..AECHHBDEA.....", "..ACIIHCAA......", ".ADHIHCA........",
              ".ACHHCA.........", "ADCCBA..........", "ABBBA...........", ".AAA............");
        icon("flux_igniter", alloy, 0, 0,
              "............K...", "...........L.K..", ".........A.KL.A.", "........AEAA.AEA",
              ".......ACEEA.ECA", "......ACCKEAECA.", ".....ADKLLKECA..", "....AEKLKKCCA...",
              "...ACEEKCCCBA...", "..ACCEEECBA.....", "..ABCIIHBA......", "...ADHHCA.......",
              "..ADCCCA........", ".ADCBBA.........", ".ABBBA..........", "..AAA...........");
    }

    static void pipeFittings() throws Exception {
        String trim = "222a30 495357 758885 a3b1a8 e1e7e5 ";
        // Mechanical fittings have flanges or hose ends. Only in-machine
        // augments use the three-contact card housing.
        icon("duct_servo", trim + "35594a 599569 9bcb7d", 1, 2,
              "...AAAA.....", "..ADEDBA....", "..ACGFBA....", ".ABCGHBBA...",
              "ACDDDCCBAAA.", "ACBGGECDEDAA", "ACBFFGCDEDBA", "ACDDCCCBCCBA",
              ".ABBBBAAAAA.", "..ACBA......", "..ABBA......", "...AA.......");
        icon("duct_turbo_servo", trim + "884530 d67c3d ffce78", 1, 2,
              "....AAAA....", "..ABDEDCBA..", ".ADCFHGGBCA.", ".BCGGFFGFCB.",
              "ACFGGGHFFGCA", "ACEFFDHCGGCA", "ACGHFCDFFGCA", "ACFGFFFGHGCA",
              ".BCGGFFGFCB.", ".ABCCGFCCBA.", "..ABBCCBBA..", "....AAAA....");
        icon("duct_retriever", trim + "285563 3b91a3 74dbe2", 1, 2,
              ".AAA........", "ADDBBA......", "AECGDBA.....", "AFCGGDBA....",
              "AFCGGGDCBAA.", "AFCGHHGCDDEA", "AFCGHHGCDCCA", "AFCGGGBCBBA.",
              "AFCGGCBBA...", "ADCGCBA.....", ".ABBA.......", "..AA........");
        icon("duct_regulator", trim + "82512a cb9144 f5ca75", 1, 1,
              ".....AAAA....", "....AFHGGA...", "....AGFFGA...", ".....ACCA....",
              "..AAACDCAA...", ".ADEDDCDDEDA.", "ADDBBCCDDBBCA", "ACCFFCHGCCCBA",
              "ACCDDDDGCCCBA", ".ABBCCCBABBA.", "...ACDCA.....", "...ABBBA.....", "....AAA......");
        icon("duct_distributor", trim + "493356 846094 c99edd", 1, 2,
              "AA......AA...", "ADEA..AEDA...", "ACDDAADDCA...", ".ACCDDCCA....",
              "..ACGGGCA....", "...AHGHCA....", "..ACFFFBBA...", "..ACDDECCA...",
              "...ACCBBA....", "...ACDCA.....", "...ABBBA.....", "....AAA......");
        icon("duct_cap", trim + "642c29 ac4940 ed7860", 0, 2,
              ".....AAAAAA.....", "...ABDDDCCBBA...", "..ACDGGGGGDCBA..", ".ABCHHGGGGGDCBA.",
              "ADDCHFGGGGGGCDDA", "ACCCGFFFFFGGCCCA", "ACCCGFFFFFFGCCCA", ".ABCDGGGGGGDCBA.",
              "..ABCDGGGGDCBA..", "...ABCCCCCCBA...", ".....ABBBBA.....");
    }

    static void capsuleMarks() throws Exception {
        String glass = "21323b 47717a 93b1ac e1ece0 ";
        // Small emblems sit inside the upper glass. The rim, grip and brass
        // clasp of the reusable capsule are still visible on every filled item.
        for (var pair : Map.of(
              "chicken", "....E.../..CDDE../.CDDDFFC/..CDFE../...CC...",
              "cow", ".D....D./.CEFFEC./..FEEFCC/..ECCEC./...FF...",
              "pig", "EE....EE/.FFFFF../.FCDCF../..EDDE../..FEFE..",
              "sheep", "..DDDD../.DCDDCD./.DDDDFD./..EFFEE./...EE...",
              "creeper", "...FFFF./..FEEF../..FFFF../...EE.../..EFEF..",
              "zombie", "..EEEE../..FEEF../..FFEEC./..EFFFC./...CCC..",
              "spider", ".C....C./C.CEEC.C/.CEFFEC./.CEEEEC./C.C..C.C",
              "blaze", "..F..F../.E.FF.E./.ECCEE../..EFF.E./.E..E...",
              "slime", "......../..FFFF../.FCFFCF./.FFFFEF./..EEEE..",
              "magma_cube", "..EEEE../.FFFFFF./..EEEE../.FCDDCF./..EEEE..").entrySet()) {
            String pigment = switch (pair.getKey()) {
                case "chicken", "blaze" -> "b6611c ffcd66";
                case "cow" -> "664436 a47c5e";
                case "pig" -> "a85d62 f7a7a2";
                case "sheep" -> "6d7576 c7cec5";
                case "creeper", "slime" -> "3d714d 94c875";
                case "zombie" -> "467568 77a483";
                case "spider" -> "4d3b4b c9574d";
                default -> "7f322c f38b35";
            };
            var mark = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
            paint(mark, pair.getValue().split("/"), glass + pigment, 4, 2);
            paint(mark, new String[]{"ABBC","BBBB","ABB."}, "40696b 5e9891 9ac7b8", 6, 10);
            write("item/capsule_mark/" + pair.getKey(), mark);
        }
    }

    static void elementalLiquids() throws Exception {
        icon("bucket_fill/pyrotheum", "aa2523 de4528 fd8524 ffdf57 fffdd3", 3, 3,
              "BCDEEEDCCB", ".CDDDCCBB.", "..CBBAAC..", "...BA.....", "...A......");
        icon("bucket_fill/cryotheum", "155495 128cc8 35d8f1 98fafa f4ffff", 3, 3,
              "BCDDEDEDCB", ".CDDDCCCB.", "..CB.BDD..", "......DC..", "......C...");
        icon("bucket_fill/aerotheum", "267264 50af7d 98e89c daffad ffffed", 3, 2,
              "...D..D...", "BCDEDDDECB", ".CBDDDDCB.", "...CBCC...");
        icon("bucket_fill/petrotheum", "793844 b6623a db874a f6c873 fff6c4", 3, 3,
              "BCDCCDCEDB", "BCBDCCDCCB", ".ACBBCCCB.", "..AA..BB..", ".......A..");
    }

    static void tube(String kind, String palette) throws Exception {
        // Longitudinal rails. The profile meets itself at both block boundaries.
        String[] stripes = new String[16];
        java.util.Arrays.fill(stripes, "ABBCDEFFGGHIJKKL");
        write("block/" + kind + "_duct_tube", sprite(stripes, palette));
    }
    public static void main(String[] args) throws Exception {
        tube("item",   "273234 71827c c3d3bf 354e39 84bf55 caf38b 90cf59 6ca542 487539 23382d 51635e 21292b");
        tube("fluid",  "233139 6c8086 b2d1d3 21495a 55bfcf a5f1ef 56c9d8 3599b4 25607c 17313a 52676d 21292b");
        tube("energy", "322c2c 796b61 c9b696 6c3822 ff9e36 ffe696 f9a633 d67527 984625 432b21 675749 292424");
        String[] coupling = {
            "BBBBBBBBBBBBBBBB","BFFFFFFFFFFFFFEB","BFIIIIIIIIIIIEKB","BFIKKKKKKKKKKEKB",
            "BFIKLLLLLLLLKEKB","BFIKLNNNNNNLKEKB","BFIKLNOOOONLKEKB","BFIKLNPPOONLKEKB",
            "BFIKLNPPOONLKEKB","BFIKLNOOOONLKEKB","BFIKLNNNNNNLKEKB","BFIKLLLLLLLLKEKB",
            "BFEKKKKKKKKKKEKB","BEEEEEEEEEEEEEKB","BKKKKKKKKKKKKKKB","BBBBBBBBBBBBBBBB"};
        write("block/item_duct",sprite(coupling,METAL+" 487e52 8ccf70 dbef9f"));
        write("block/fluid_duct",sprite(coupling,METAL+" 226676 59c3cf a0f5ec"));
        write("block/energy_duct",sprite(coupling,METAL+" 954926 e59142 ffd676"));
        String conductor = "613424 e19848 ffd88e";
        String plated = METAL.replace("899797", "cc763a").replace("adb9b6", "f5b55e");
        write("block/signalum_item_duct",sprite(coupling,plated+" 487e52 8ccf70 dbef9f"));
        write("block/signalum_fluid_duct",sprite(coupling,plated+" 226676 59c3cf a0f5ec"));
        tube("signalum_item", conductor+" 354e39 84bf55 caf38b 90cf59 6ca542 487539 23382d b15e32 21292b");
        tube("signalum_fluid", conductor+" 21495a 55bfcf a5f1ef 56c9d8 3599b4 25607c 17313a b15e32 21292b");
        String bronze = "884530 d67c3d ffce78 ffe5a2 637577 afbcb9";
        String cool = "285563 3b91a3 74dbe2 a6f2eb 657376 bccbc6";
        String green = "35594a 599569 9bcb7d d1e59a 657376 bccbc6";
        pipeFittings();
        capsuleMarks();
        elementalLiquids();
        part("reconstruction_augment",bronze,".FF..FF./.FE..EE./..FFFF../...FE.../..FE..../.FE..CD./FE...DC.");
        part("boiler_conversion_augment",bronze,"..F..F../.F..F.../..F..F../.EEEEEE./.EDCCDE./.EBAABE./..EEEE..");
        part("turbine_conversion_augment",cool,"..FC..../..FCC.F./EE.C.FF./.EEDDEE./.FF.C.EE/.F.CCF../....CF..");
        part("resin_funnel_augment",bronze,"FFFFFFFF/.ECCCCE./..EBBE../...EE.../...CD.../...BC.../....B...");
        part("reflux_column_augment",cool,"..FFFF../.EC..CE./.E.FF.E./.EB..BE./.E.FF.E./.ED..DE./..EEEE..");
        handTools();
        for (int level = 0; level < 3; level++) {
            String suffix = level == 0 ? "" : level == 1 ? "_filled" : "_full";
            String pores = level == 0 ? "785035 56382c" : level == 1 ? "b76434 813e2c" : "ffb745 e36a29";
            icon("heatproof_sponge" + suffix, "423830 675440 997c54 bd9c65 dec38c " + pores, 0, 0,
                  ".......BA.......", ".....BDEDBA.....", "...BDEEFEECCA...", ".BDEEFEDDDFCCBA.",
                  "ACDEDEEFFDDCCBBA", "ACCCEDDEDDCCBCBA", "ACCFCCDDCCBCGCCA", "ACFFCCDDCBFGCCCA",
                  "ACDCGCCCCBFGCCBA", "ACCFFCCDCBCCGGBA", ".BCFFCCDCBCGGGBA", ".BCCDCFFCBGCCBA.",
                  "..BCCCCFCBBBA...", "....BCCCBBA.....", "......BBA.......", "................");
        }
        // The pickup tank's sight glass sits in the handpiece. Contents never
        // recolor its metal frame or alter its inventory data.
        var pump = ImageIO.read(ROOT.resolve("item/fluivac.png").toFile());
        for (int level=2;level>=0;level--) {
            var state = new BufferedImage(16,16,BufferedImage.TYPE_INT_ARGB);
            state.setRGB(0,0,16,16,pump.getRGB(0,0,16,16,null,0,16),0,16);
            for(int y=5;y<=9;y++)for(int x=2;x<=10;x++) {
                int color = state.getRGB(x,y) & 0xffffff;
                if(color != 0x58a4a5 && color != 0x87d2ca && color != 0x3d8085) continue;
                boolean filled = level == 2 || level == 1 && y >= 8;
                int glass = color == 0x87d2ca ? 0xbfe1e4 : color == 0x58a4a5 ? 0x69868b : 0x344047;
                state.setRGB(x,y,0xff000000 | (filled ? color : glass));
            }
            write("item/fluivac" + (level==0?"":level==1?"_filled":"_full"), state);
        }
        part("wireless_charging_augment",cool,"..FFFF../.F....F./..CCCC../.C....C./...CC.../...FF.../..EEEE..");
        write("item/plate_link",sprite(new String[]{
            "................",".........BBBB...","........BHHHHB..",".......BHEFFEH B.".replace(" ",""),
            ".......BHFKKFH B.".replace(" ",""),".......BHEFFEH B.".replace(" ",""),"......BFBHHHHB..",".....BIF BBBBB...".replace(" ",""),
            "....BIFB........","...BIFB.........","..BIFB..........",".BIFB...........",
            ".BFB............","..B.............","................","................"}, METAL));
        var recorded = ImageIO.read(ROOT.resolve("item/plate_link.png").toFile());
        paint(recorded, new String[]{"..A.","AABA",".BA."}, "3d8085 87d2ca", 9, 4);
        write("item/plate_link_recorded", recorded);
        var panel = new String[]{"BBBBBBBBBBBBBBBB","BFFEEEEEEEEEEFFB","BFBKKKKKKKKKKBFB","BEKLLLLLLLLLLKEB",
            "BEKLMMMMMMMMLKEB","BEKLMMMMMMMMLKEB","BEKLMMMMMMMMLKEB","BEKLMMMMMMMMLKEB",
            "BEKLMMMMMMMMLKEB","BEKLMMMMMMMMLKEB","BEKLMMMMMMMMLKEB","BEKLMMMMMMMMLKEB",
            "BEKLLLLLLLLLLKEB","BFBKKKKKKKKKKBFB","BFFEEEEEEEEEEFFB","BBBBBBBBBBBBBBBB"};
        for (var entry : Map.of(
            "charge_plate","...DD.../..DD..../.DD...../.DDDDDD./....DD../...DD.../..DD....",
            "impulse_plate","...DD.../..DDDD../.DD..DD./DD.DD.DD/...DD.../...DD.../...DD...",
            "traction_plate","...DD.../..DDDD../.DD..DD./......../...CC.../..CCCC../.CC..CC.",
            "shift_plate","...DD.../..DDDD../.DD..DD./......../.DDDDDD./......../.DDDDDD.",
            "signal_plate","...DD.../..D..D../.D....D./...DD.../...DD.../...DD.../.DDDDDD.",
            "teleport_plate","..DDDD../.D....D./D..CC..D/D.C..C.D/D..CC..D/.D....D./..DDDD..",
            "viaduct_station","..DDDD../.D....D./.D.DD.D./.D.DD.D./.D....D./..DDDD../.DD..DD.",
            "viaduct",".CCCCCC./C......C/C......C/C......C/C......C/C......C/.CCCCCC.",
            "express_viaduct",".DDDDDD./D......D/D..CC..D/D.C..C.D/D..CC..D/D......D/.DDDDDD.").entrySet()) {
            var plate = sprite(panel,METAL);
            String id = entry.getKey();
            String palette = switch (id) {
                case "signal_plate" -> "842b22 c83529 f26943 ff4933";
                case "teleport_plate", "shift_plate" -> "492679 743ba8 b771ec e6b8ff";
                case "traction_plate", "viaduct" -> cool;
                case "charge_plate" -> green;
                default -> bronze;
            };
            paint(plate,entry.getValue().split("/"),palette,4,4);
            write("block/"+id,plate);
        }
        part("creature_processing_augment",green,"..FFFF../.EC..CE./.E.BB.E./..CFFC../..BFFB../.E.CC.E./..EEEE..");
        write("item/capture_capsule",sprite(new String[]{
            "................","......AAAA......","....AABBCCAA....","...ABDEEEECCA...",
            "..ABDEEFFEECCA..","..ABDEFGGFECCA..",".AABBBFGGFCCCAA.",".AHHHHIIJJKKKKA.",
            ".AKKKKJIIJKKKKA.",".AACCCFGGFCBBAA.","..ACCCFGGFCBBA..","..ACCDFEEFCBBA..",
            "...ACCDDECCBA...","....AACCCCAA....","......AAAA......","................"},
            "20282d 52636a 819899 b0cdcc d9f2e9 47838a 72c4be b16739 eca547 ffd88e 81452d"));
        part("elemental_catalyzer_augment",green,"..FFF.../.F.B.F../.E.CB.E./..CDDCE./.E.BC.E./..F.B.E./...EEE..");
        part("cogeneration_augment","9a5132 d88440 ffca77 e4ece8 438797 86dce1","DD....DD/.ED..DC./.FE..CB./..FEDB../...DD.../...FD.../...EE...");
        part("pyro_concentrator_augment",bronze,"....B.../...BC.../..BCC.B./.BCCDBC./.ABDCBA./..ABBA../.FFFFFF.");
        part("tectonic_initiator_augment","633d31 95553c ce8050 ecb373 718083 c0ccc8","...FF.../..FEEF../.F.BC.F./..CDDC../.BC..CB./BA....AB/EE....EE");
        part("isentropic_reservoir_augment",cool,".FFFFFF./..E..E../..ECCE../..EDCE../..ECBE../..EBBE../.EEEEEE.");
        part("closed_loop_cooling_augment",cool,"..ECB.../.CD..BB./.C...BCB/.B....B./BCB...C./.BB..DC./...BCE..");
        write("item/pyrotheum_dust",sprite(POWDER,"f28536 d55322 9d2815 ffd76d c64318 792019"));
        write("item/cryotheum_dust",sprite(POWDER,"88dfea 4aafd0 2c6697 d7fcfa 3683b9 213b6a"));
        write("item/aerotheum_dust",sprite(POWDER,"a7e891 67bf80 388c6f dcffbe 51a173 245c5b"));
        write("item/petrotheum_dust",sprite(POWDER,"dc975d b8734f 814331 f5c581 99533b 60372f"));
    }
}
