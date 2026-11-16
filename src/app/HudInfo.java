package app;

/** Immutable data for one painted HUD frame. */
public final class HudInfo {

    private final String modelName;
    private final int trianglesDrawn;
    private final int totalTriangles;
    private final double fps;
    private final double renderMs;
    private final int renderWidth;
    private final int renderHeight;
    private final String modeName;
    private final boolean helpVisible;
    private final boolean hudVisible;

    public HudInfo(String modelName, int trianglesDrawn, int totalTriangles,
                   double fps, double renderMs, int renderWidth, int renderHeight,
                   String modeName, boolean helpVisible, boolean hudVisible) {
        this.modelName = modelName;
        this.trianglesDrawn = trianglesDrawn;
        this.totalTriangles = totalTriangles;
        this.fps = fps;
        this.renderMs = renderMs;
        this.renderWidth = renderWidth;
        this.renderHeight = renderHeight;
        this.modeName = modeName;
        this.helpVisible = helpVisible;
        this.hudVisible = hudVisible;
    }

    public String getModelName() { return modelName; }
    public int getTrianglesDrawn() { return trianglesDrawn; }
    public int getTotalTriangles() { return totalTriangles; }
    public double getFps() { return fps; }
    public double getRenderMs() { return renderMs; }
    public int getRenderWidth() { return renderWidth; }
    public int getRenderHeight() { return renderHeight; }
    public String getModeName() { return modeName; }
    public boolean isHelpVisible() { return helpVisible; }
    public boolean isHudVisible() { return hudVisible; }
}
