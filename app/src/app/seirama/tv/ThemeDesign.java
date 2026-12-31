package app.seirama.tv;

/** Visual contracts for the TV themes. Preference IDs stay stable across upgrades. */
enum ThemeDesign {
    NEO(false,  6,  6,  .21f, .84f, 0f, 0f),
    YOU(true,  29, 23,  .25f, .95f, .16f, .065f),
    EXPRESSIVE(true,38,38,.29f,.79f,.29f,.13f),
    NOTHING(true,22,16,.19f,.98f,0,0),
    GALLERY(true,18,14,.21f,.96f,.08f,.05f),
    ANIME(true,25,22,.245f,.88f,.20f,.085f);

    final boolean material;
    final float card, control, response, damping, containerTint, emphasis;
    ThemeDesign(boolean material,float card,float control,float response,float damping,float tint,float emphasis){
        this.material=material;
        this.card=card;
        this.control=control;
        this.response=response;
        this.damping=damping;
        containerTint=tint;
        this.emphasis=emphasis;
    }
    static ThemeDesign from(int id){
        switch(id){
            case MaterialPalette.NEO:return NEO;
            case MaterialPalette.YOU:return YOU;
            case MaterialPalette.NOTHING:return NOTHING;
            case MaterialPalette.GALLERY:return GALLERY;
            case MaterialPalette.ANIME:return ANIME;
            default:return EXPRESSIVE;
        }
    }
    // Focus puts the accent on the button itself. Keep the mark legible against that fill.
    int githubTint(boolean focused,int ink,int foreground,int primary){
        if(focused || this==NEO)return ink;
        return this==NOTHING?foreground:primary;
    }
    float radius(int shape){
        if(!material || this==NOTHING || this==GALLERY || this==ANIME)return card;
        return shape==1?card+15:shape==2?card*.53f:card;
    }
    int monitorBadge(int accent,int neoTint){
        if(this==NEO)return neoTint;
        if(this==NOTHING)return MaterialPalette.SIGNAL;
        return MaterialPalette.mix(accent,0xFFFFFFFF,this==EXPRESSIVE?.06f:.23f);
    }
    int monitorTile(int accent,boolean dark){
        if(this==NEO)return NeoPalette.forNight(dark).card;
        if(this==NOTHING)return dark?0xFF090909:0xFFEFEFEF;
        return MaterialPalette.mix(MaterialPalette.surface(accent,dark),MaterialPalette.base(accent,dark),
                this==EXPRESSIVE?.74f:this==GALLERY?.55f:.62f);
    }
    // Light containers pair with dark foregrounds, including inside the dim player.
    int container(int accent){
        if(this==NOTHING)return 0xFFF6F6F6;
        return material?MaterialPalette.mix(0xFFFFFCFF,accent,containerTint):0xFFFFF9E9;
    }
    int raised(int accent,boolean dark){
        if(this==NOTHING)return dark?0xFF2C2C2C:0xFFE1E1E1;
        if(!material)return dark?0xFF292929:0xFFF5F2E9;
        return MaterialPalette.mix(MaterialPalette.surface(accent,dark),accent,emphasis);
    }
    int emphasis(int accent){
        if(this==NOTHING)return 0xFF191919;
        return material?MaterialPalette.mix(0xFF080813,accent,this==YOU?.28f:.33f):0xFF101013;
    }
    int panel(int face,int accent){
        if(this==NOTHING){
            switch(face){
                case 0xFF101013: case 0xFF111111:return 0xFF080808;
                case 0xFF302D39: case 0xFF312F39: case 0xFF1E1E1E: case 0xFF292929:return 0xFF232323;
                case 0xFFFFF9E9: case 0xFFFFFFFF:return container(accent);
                default:return 0xFFDDDDDD;
            }
        }
        if(!material)return face;
        switch(face){
            case 0xFF101013: case 0xFF111111:return MaterialPalette.base(accent,true);
            case 0xFF1E1E1E: case 0xFF302D39: case 0xFF312F39:return MaterialPalette.surface(accent,true);
            case 0xFF292929:return raised(accent,true);
            case 0xFFF5F2E9: case 0xFFFFF9E9: case 0xFFFFFFFF:return container(accent);
            case 0xFFE9E5D9:return raised(accent,false);
            case 0xFFFFD84D: case 0xFFFFD633:return accent;
            default:return MaterialPalette.mix(accent,face,this==YOU?.22f:.38f);
        }
    }
    Spring spring(int motion,float initial){
        if(!material)return new Spring(response,damping,initial);
        if(motion==1)return new Spring(.125f,1f,initial);
        return new Spring(motion==2?response*1.15f:response,motion==2?damping-.06f:damping,initial);
    }
}
