package miningsim.app;

/** Cell-tool choice is independent of the selected material and block size. */
public enum CellTool {
    BRUSH, PEN;
    public CellTool toggle() { return this==BRUSH?PEN:BRUSH; }
}
