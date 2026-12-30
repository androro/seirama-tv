package app.seirama.tv;

/** Rendering budgets shared by the launcher, player and screensaver. */
enum NeoPerformance {
    SAVE(Labels.key("Power saver"),360,10,6,83,7,2,540),
    BALANCED(Labels.key("Balanced"),486,15,10,50,8,3,720),
    MAX(Labels.key("Maximum"),960,20,20,33,9,5,900);

    static final String KEY="neoPerformance";
    static final NeoPerformance[] MODES=values();
    final String label;
    final int artCap,detailMs,radius,photoCount,photoWidth;
    final long musicNs,idleNs;
    NeoPerformance(String label,int artCap,int musicFps,int idleFps,int detailMs,int radius,int photoCount,int photoWidth){
        this.label=label;this.artCap=artCap;this.detailMs=detailMs;
        this.radius=radius;this.photoCount=photoCount;this.photoWidth=photoWidth;
        // Allow for vsync jitter so a 60 Hz panel can still draw every fourth tick at 15 fps.
        musicNs=900_000_000L/musicFps;idleNs=900_000_000L/idleFps;
    }
    static NeoPerformance from(int value){
        return value>=0 && value<MODES.length?MODES[value]:BALANCED;
    }
    boolean accepts(int width){return width>0 && width<=artCap;}
    int layoutCount(){return 2*radius+2;}
}
