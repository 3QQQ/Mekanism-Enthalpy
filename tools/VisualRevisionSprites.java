import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Original 16px sprites for the revised industrial models. Run from the project root. */
class VisualRevisionSprites {
    static final Path ROOT = Path.of("src/main/resources/assets/mekenthalpy/textures");
    static final int DARK=0x22282b, EDGE=0x30383b, METAL=0x4b5658, MID=0x687575, LIGHT=0x95a3a0;
    static final int GREEN=0x80b86c, CYAN=0x4e9faa, AMBER=0xca923f;
    static BufferedImage blank() { return new BufferedImage(16,16,BufferedImage.TYPE_INT_ARGB); }
    static void box(BufferedImage img,int x,int y,int w,int h,int c) {
        for(int j=y;j<y+h;j++)for(int i=x;i<x+w;i++) if(i>=0&&i<16&&j>=0&&j<16)img.setRGB(i,j,0xff000000|c);
    }
    static void frame(BufferedImage img,int x,int y,int w,int h,int fill) {
        box(img,x,y,w,h,DARK); box(img,x+1,y+1,w-2,h-2,fill);
        box(img,x,y,w-1,1,MID);box(img,x,y,1,h-1,METAL);
    }
    static int shade(int c,double f) {
        return (Math.min(255,(int)(((c>>16)&255)*f))<<16)|(Math.min(255,(int)(((c>>8)&255)*f))<<8)|Math.min(255,(int)((c&255)*f));
    }
    static void save(String key,BufferedImage img)throws Exception {
        Path p=ROOT.resolve(key+".png");Files.createDirectories(p.getParent());ImageIO.write(img,"png",p.toFile());
    }
    static void tube(String id,int color,boolean composite,boolean cryo,boolean liquid)throws Exception {
        var img=blank();box(img,0,0,16,16,EDGE);
        box(img,0,0,2,16,DARK);box(img,14,0,2,16,DARK);
        box(img,2,0,2,16,MID);box(img,12,0,2,16,METAL);
        box(img,4,0,8,16,DARK);box(img,5,0,6,16,shade(color,.56));
        box(img,6,0,4,16,color);box(img,6,0,1,16,shade(color,1.22));
        if(!liquid){box(img,4,7,8,2,EDGE);box(img,4,0,8,1,EDGE);}
        if (composite) {
            // Use the signalum ingot's own red-orange conductor rails.
            box(img, 1, 0, 1, 16, 0x8c0003);
            box(img, 2, 0, 1, 16, 0xfb6114);
            box(img, 3, 0, 1, 16, 0xd31b00);
            box(img, 12, 0, 1, 16, 0xbb1400);
            box(img, 13, 0, 1, 16, 0x8c0003);
        }
        if (cryo) {
            box(img, 1, 0, 3, 16, 0x155495); box(img, 12, 0, 3, 16, 0x128cc8);
            for (int y=1;y<16;y+=4) {
                box(img, 1, y, 2, 1, 0x98fafa);
                box(img, 2, y+1, 2, 1, 0x35d8f1);
                box(img, 12, y, 2, 1, 0x35d8f1);
            }
        }
        box(img,0,15,16,1,DARK);save("block/visual/"+id+"_tube",img);
        var hub=blank();frame(hub,0,0,16,16,EDGE);frame(hub,3,3,10,10,DARK);
        box(hub,5,5,6,6,shade(color,.48));box(hub,6,6,4,4,color);
        if (composite || cryo) {
            box(hub,2,4,2,8,composite ? 0xd31b00 : 0x35d8f1);
            box(hub,12,4,2,8,composite ? 0xbb1400 : 0x128cc8);
        }
        box(hub, 6, 5, 4, 1, shade(color, 1.2));
        box(hub, 7, 7, 2, 2, DARK);
        save("block/visual/"+id+"_hub",hub);
    }
    static void portBand(String id, int dark, int mid, int light, String marks) throws Exception {
        var img = blank();
        box(img,0,0,16,16,0x495156);
        for (int x=0; x<16; x++) {
            int pigment = switch (marks.charAt(x)) {
                case '+' -> light;
                case '=' -> mid;
                case '.' -> dark;
                default -> 0x798587;
            };
            box(img,x,2,1,12,pigment);
            box(img,x,3,1,1,shade(pigment,1.1));
        }
        save("block/visual/fitting_" + id,img);
    }

    static BufferedImage chassis(){
        var img=blank();box(img,0,0,16,16,DARK);frame(img,1,1,14,14,METAL);
        box(img,2,2,12,1,LIGHT);box(img,2,13,12,1,EDGE);
        for(int x:new int[]{1,13})for(int y:new int[]{1,13}){box(img,x,y,2,2,EDGE);box(img,x,y,1,1,MID);}
        return img;
    }
    // This is the existing project's six-tone machine housing palette. Accents use
    // the same off/on colors as its transposer, press, brewer and fuel generators.
    static int machineColor(char key, boolean active) {
        return switch (key) {
            case 'a' -> 0x373e42;
            case 'b' -> 0x495156;
            case 'c' -> 0x292d31;
            case 'd' -> 0x798587;
            case 'e' -> 0x96a1a0;
            case 'f' -> 0x5d6669;
            case 'g' -> 0x171b20;
            case 'h' -> 0xb5bfba;
            case 'u' -> 0x3e2b27;
            case 'v' -> active ? 0xa96432 : 0x74422b;
            case 'k' -> active ? 0xd59548 : 0x8d5834;
            case 'i' -> 0xb6ebe0;
            case 'o' -> 0xf78125;
            case 'x' -> 0xffc74c;
            case 't' -> 0x213b46;
            case 'w' -> active ? 0x5398a6 : 0x346475;
            case 'y' -> active ? 0x80c8c7 : 0x5398a6;
            case 'l' -> 0x31453a;
            case 'm' -> active ? 0x79a368 : 0x4d714e;
            case 'n' -> active ? 0xafd38a : 0x79a368;
            case 'q' -> 0x262238;
            case 'p' -> active ? 0x815484 : 0x50405e;
            case 'z' -> active ? 0xad7db1 : 0x50405e;
            case 'r' -> active ? 0x8d2730 : 0x641d28;
            case 's' -> active ? 0xb73839 : 0x8d2730;
            default -> throw new IllegalArgumentException("Unknown machine color " + key);
        };
    }

    static void panel(BufferedImage image, String pattern, int x, int y, int width, boolean active) {
        String[] rows = pattern.split("/");
        for (int row = 0; row < rows.length; row++) {
            if (rows[row].length() != width) throw new IllegalArgumentException(rows[row]);
            for (int col = 0; col < width; col++) {
                box(image, x + col, y + row, 1, 1, machineColor(rows[row].charAt(col), active));
            }
        }
    }

    static BufferedImage existingFront(String name) throws Exception {
        // ImageIO loads a fresh copy: keep the approved outer frame and its
        // asymmetric highlights exactly, and only replace the functional inset.
        return ImageIO.read(ROOT.resolve("block/machine/" + name + ".png").toFile());
    }

    static void machine(String id, boolean active) throws Exception {
        if (id.equals("steam_dynamo") || id.equals("reactant_dynamo")) {
            var img = existingFront("combustion_dynamo");
            String part = id.equals("steam_dynamo")
                  ? "ddeeeeeddd/cccccccccc/cgttgttggc/cgwygywggc/cgvkvkvvgc/ccbfddfbcc"
                  : "dddeeddddd/cgggccttcc/cguvddwwtc/cgvkddwytc/cgvvddwwtc/ccccddcccc";
            panel(img, part, 3, 7, 10, active);
            if (active && id.equals("steam_dynamo")) {
                panel(img, "iyi/wtw", 6, 9, 3, true);
                panel(img, "voxoxv", 5, 11, 6, true);
            } else if (active) {
                panel(img, "kox/vok", 4, 9, 3, true);
                panel(img, "yiy/wyw", 9, 9, 3, true);
            }
            save("block/machine/" + id + (active ? "_active" : ""), img);
            return;
        }

        var img = existingFront("pulverizer");
        String inset = switch (id) {
            // The guides, ram and contact pad describe where the tool meets the block.
            case "autonomous_activator" ->
                  "bfddedddddfb/bcccdffdcccb/fcdgduudgdcf/dfggdvvdfgfd"
                  + "/ehfgduudgfhe/vvvhdeedhvvv/uccghddhggcu/bccgdeedggcb"
                  + "/bffcdffdcffb/fbbvbbccmbbf";
            // The teeth point into an open bore; the lower slot is the drop chute.
            case "terrain_breaker" ->
                  "bffddedddffb/bfcdhvvhdcfb/ccdhdggdhdcc/cvhggddggdvc"
                  + "/cudgfhhfgduc/cvdgfhhfgdvc/cudggddggduc/bccdhedhddcb"
                  + "/bbfccgcccfbb/fbrggggggvbf";
            // A split gate around a capsule chamber and the separate dispensing slot.
            case "creature_encapsulator" ->
                  "bbfdddhddfbb/bfvdwwwwdvfb/fcdwtyllwdcf/fcgtymmmtgcf"
                  + "/dvvggddggvvd/dkkedeedekkd/fcgtmnmmtgcf/fcdwttttwdcf"
                  + "/bfdddwwdddfb/bbmcggggcrbb";
            case "arcane_ensorcellator" ->
                  "bbfddddddfbb/bcqdddeddqcb/fcqwpzzpwtcf/fcgwqzzqwgcf"
                  + "/fcgqqppqqgcf/bcdggvvggdcb/bcdefvvfedcb/bcddeddefdcb"
                  + "/bfccccccccfb/fbtggggggvbf";
            // Three metering jets above the die, liquid sight glass and a bottom discharge.
            case "fluid_fabricator" ->
                  "bddddeeddddb/bcvdvvdvcdwb/fcdgdgdgcdyb/fcggggggcdwb"
                  + "/bcddedddcdwb/bcfcfcfccdtb/bcdededdcdwb/bfcddddfcdfb"
                  + "/bffcccccccbb/fbvggggggtbf";
            case "thermal_mediator" ->
                  "bfddddddddfb/bcdecdedwtcb/fcgdggdgwygf/fcdecdedwtcf"
                  + "/fcgdggdgwygf/bcdecdedwtcb/bcgdggdgwygb/bcdecdedwtcb"
                  + "/bfccffcccdfb/fbtbbccbbvbf";
            case "viaduct_station" ->
                  "bbfddddddfbb/bfccccccccfb/fcdwwwwwwdcb/bcdtyyywtdcb"
                  + "/fcdttwwttdcb/bcdggddggdcb/fcdgdhhdgdcb/bcdggddggdcb"
                  + "/bfccccccccfb/fbbmbbccvbbf";
            case "redstone_relay" ->
                  "bbfddddddfbb/bfccccccccfb/fcdrrsrrgdcb/bcdggdgggdcb"
                  + "/fcdgdgdggdcb/bcdgdddgddcb/fcdggdgggdcb/bcdrrsrrgdcb"
                  + "/bfccccccccfb/fbbrbbccrbbf";
            default -> throw new IllegalArgumentException(id);
        };
        panel(img, inset, 2, 3, 12, active);
        if (active) {
            // Only the working part moves or lights. Reuse the state's normal model
            // and its exact item/side orientation.
            switch (id) {
                case "autonomous_activator" -> panel(img, "vhheehhv/ggdhhdgg", 4, 8, 8, true);
                case "terrain_breaker" -> panel(img, "gheddh/dhgged/edgghd/gheddh", 5, 6, 6, true);
                case "creature_encapsulator" -> panel(img, "yny/min", 6, 6, 3, true);
                case "thermal_mediator" -> panel(img, "tiy/wwy/tyi/yww/tiy", 10, 5, 3, true);
                case "arcane_ensorcellator" -> panel(img, "pzzp/qzzq/qpzq", 6, 6, 4, true);
                case "fluid_fabricator" -> panel(img, "wgwgw/ygygy", 5, 6, 5, true);
            }
        }
        if (id.equals("viaduct_station") || id.equals("redstone_relay")) {
            save("block/visual/" + id, img);
        } else {
            save("block/machine/" + id + (active ? "_active" : ""), img);
        }
    }

    public static void main(String[] args)throws Exception {
        tube("item_duct",GREEN,false,false,false);tube("fluid_duct",CYAN,false,false,true);
        tube("energy_duct",AMBER,false,false,true);tube("signalum_item_duct",GREEN,true,false,false);
        tube("signalum_fluid_duct",CYAN,true,false,true);tube("cryo_energy_duct",AMBER,false,true,true);
        tube("viaduct",0x668f95,false,false,true);tube("express_viaduct",0xcda56b,true,false,true);
        for(String id:new String[]{"autonomous_activator","terrain_breaker","creature_encapsulator","arcane_ensorcellator",
                "fluid_fabricator","thermal_mediator","steam_dynamo","reactant_dynamo"})
            for(boolean active:new boolean[]{false,true})machine(id,active);
        var side=chassis();for(int y=5;y<12;y+=2)box(side,5,y,6,1,DARK);
        for(int x:new int[]{2,13})for(int y:new int[]{2,13})box(side,x,y,1,1,0x598a62);
        save("block/visual/machine_side",side);
        var detail=blank();frame(detail,0,0,16,16,METAL);box(detail,3,3,10,10,LIGHT);box(detail,4,4,8,8,MID);
        save("block/visual/machine_detail",detail);
        var clamp=blank();box(clamp,0,0,16,16,EDGE);
        box(clamp,0,0,16,2,MID);box(clamp,0,14,16,2,DARK);
        box(clamp,0,0,2,16,METAL);box(clamp,14,0,2,16,METAL);
        save("block/visual/duct_clamp",clamp);
        machine("viaduct_station", false);
        machine("redstone_relay", false);
        portBand("servo",0x35594a,0x599569,0x9bcb7d,"--..====++++..--");
        portBand("turbo",0x884530,0xd67c3d,0xffce78,"-.=++..=++..=++-");
        portBand("retriever",0x285563,0x3b91a3,0x74dbe2,"-++==..--..==++-");
        portBand("regulator",0x82512a,0xcb9144,0xf5ca75,"-++=..+=..+.--.-");
        portBand("distributor",0x493356,0x846094,0xc99edd,"-..++==--==++..-");
        portBand("cap",0x642c29,0xac4940,0xed7860,"=++..=++..=++..=");
        portBand("filter",0x495156,0x798587,0xb5bfba,"-+=..+=..+=..+=-");
        var cover=blank();frame(cover,0,0,16,16,0x768885);
        box(cover,1,1,14,1,0xc5ccc3);box(cover,1,2,1,12,0xa3b1a8);
        box(cover,14,2,1,12,0x5c7c7b);box(cover,2,14,12,1,0x4a666a);
        for(int x:new int[]{1,13})for(int y:new int[]{1,13}){
            box(cover,x,y,2,2,0x4a666a);box(cover,x,y,1,1,0xe1e7e5);
        }
        save("item/duct_cover",cover);
        var edge=blank();box(edge,0,0,16,16,0x495156);
        box(edge,0,14,16,1,0x798587);box(edge,1,14,2,1,0xb5bfba);
        box(edge,4,15,8,1,0x292d31);save("block/visual/plate_edge",edge);
        for(String id:new String[]{"steam","reactant"}){
            var inlet=blank();
            // Dynamo inset faces sample UV 6..10. Both streams occupy the same port.
            box(inlet,0,0,8,16,0xe2a452);box(inlet,8,0,8,16,id.equals("steam")?0x80c8c7:0x5398a6);
            box(inlet,6,6,1,1,0xffe192);box(inlet,9,6,1,1,0xb6ebe0);
            save("block/visual/"+id+"_inlet",inlet);
        }
        String[] colors={"white","orange","magenta","light_blue","yellow","lime","pink","gray","light_gray","cyan","purple","blue","brown","green","red","black"};
        int[] rgb={0xe9ebe6,0xe4a04e,0xb85bbd,0x7dbbd4,0xe8d35d,0x91c65b,0xe79aab,0x5e6568,0xb3b9b4,0x4999a2,0x8759a7,0x506da9,0x86684d,0x628754,0xbb5d4f,0x35393e};
        for(int i=0;i<colors.length;i++)for(boolean on:new boolean[]{false,true}){
            var lamp = chassis();
            frame(lamp, 2, 2, 12, 12, 0x495156);
            for (int x : new int[]{3,8}) for (int y : new int[]{3,8}) {
                box(lamp,x,y,5,5,shade(rgb[i],on ? .83 : .36));
                box(lamp,x,y,4,4,shade(rgb[i],on ? 1 : .51));
                box(lamp,x,y,3,1,shade(rgb[i],on ? 1.18 : .60));
                box(lamp,x,y+1,1,1,shade(rgb[i],on ? 1.09 : .58));
            }
            save("block/visual/lamp_" + colors[i] + (on ? "_on" : "_off"), lamp);
            var lumium = chassis();
            box(lumium,2,2,12,12,0x373e42);
            for (int x : new int[]{2,12}) {
                box(lumium,x,2,2,12,0xb6611c);box(lumium,x,2,1,12,0xe2bc5d);
                box(lumium,x,2,1,2,0xffed95);box(lumium,x,12,1,1,0xd3933a);
            }
            for(int y=3;y<=11;y+=4) {
                box(lumium,4,y,8,3,shade(rgb[i],on ? .78 : .34));
                box(lumium,4,y,8,2,shade(rgb[i],on ? 1 : .49));
                box(lumium,5,y,5,1,shade(rgb[i],on ? 1.2 : .60));
            }
            save("block/visual/lumium_lamp_" + colors[i] + (on ? "_on" : "_off"), lumium);
        }
        mineral("destabilized_redstone_mineral","34353b 53555b 7c8183 a3a6a4 651d28 b32c33 f3553f",
              "....AAAB...", "..AABCDBA..", ".ABBCDGFBA.", "ABBDDGFBBA.", "ABCDGFCCBA.",
              "ACDFFCCBGBA", ".AGFGCCGFCBA", ".AFFBBFGCBBA", "..ABCCFCBBA", "...AABBBBA.", ".....AAAA..");
        mineral("energized_glowstone_mineral","40292c 653e3b 8e5147 ba7060 9c642e e6a945 ffe78a",
              "...AAA..AA..", ".AABCDABCCA.", "ABCGFBCDECA.", ".BCFECBBFCAA", "ABDBBCFFGFCB",
              "ACCBEFGFECBA", "ABBFDCCBBFBA", ".ABBBCEGECB.", "...ABBFFBBA.", "....ABBBBA..");
        mineral("resonant_ender_mineral","746f52 98956e c1bd8b dedbb0 134955 277d85 78cbb3",
              "......AAB..", "....AABDCB.", "...ABDGCCBA", "..ABCFFDCBA", ".ABDGFECDCA",
              ".ABGFEDDCBA", "ABGFECCCBA.", "ACFFBBCBA..", ".ABCCBBA...", "..AABBA....");
    }

    static void mineral(String id, String colors, String... rows) throws Exception {
        var img=blank();
        String[] palette=colors.split(" ");
        for(int y=0;y<rows.length;y++)for(int x=0;x<rows[y].length();x++){
            char pixel=rows[y].charAt(x);
            if(pixel!='.') box(img,x+2,y+2,1,1,Integer.parseInt(palette[pixel-'A'],16));
        }
        save("item/"+id,img);
    }
}
