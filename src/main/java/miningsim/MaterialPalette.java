package miningsim;

import java.awt.*;
import java.util.EnumMap;
import java.util.function.Consumer;
import javax.swing.*;
import miningsim.app.CellTool;
import miningsim.render.Java2DRenderer;
import miningsim.world.Material;

/** Presentation only: the sandbox owns selection and availability. */
final class MaterialPalette extends JPanel implements Scrollable {
    private final EnumMap<Material,JToggleButton> materials=new EnumMap<>(Material.class);
    private final EnumMap<CellTool,JToggleButton> tools=new EnumMap<>(CellTool.class);
    MaterialPalette(Consumer<Material> select, Consumer<CellTool> selectTool, Runnable focus) {
        super(); setLayout(new BoxLayout(this,BoxLayout.Y_AXIS)); setBackground(new Color(19,24,31));
        JPanel toolRow=row(); toolRow.add(label("Drawing tool"));
        for(CellTool tool:CellTool.values()) {
            JToggleButton b=button(tool.name(),new ToolIcon(tool==CellTool.BRUSH?ToolIcon.Shape.BRUSH:ToolIcon.Shape.PEN,18));
            b.setToolTipText("B toggles BRUSH / PEN"); b.addActionListener(e->{selectTool.accept(tool); focus.run();}); tools.put(tool,b); toolRow.add(b);
        }
        add(toolRow);
        group("Fixed materials",new Material[]{Material.STONE,Material.GRANITE,Material.LIMESTONE,Material.MARBLE,Material.WOOD},new String[]{"3","7","8","9","4"},select,focus);
        group("Granular materials",new Material[]{Material.SAND,Material.SOIL,Material.GRAVEL,Material.STONE_GRIT,Material.GRANITE_GRIT,Material.LIMESTONE_GRIT,Material.MARBLE_GRIT},new String[]{"Shift+1","Shift+6","Shift+5","Shift+3","Shift+7","Shift+8","Shift+9"},select,focus);
        group("Liquids",new Material[]{Material.WATER},new String[]{"2"},select,focus);
    }
    private JPanel row() {
        JPanel p=new JPanel(new FlowLayout(FlowLayout.LEFT,5,3) {
            @Override public Dimension preferredLayoutSize(Container target) {
                synchronized(target.getTreeLock()) {
                    int width=MaterialPalette.this.getWidth();
                    if(width<=0) width=800;
                    width=Math.max(180,width);
                    int x=5, height=3, rowHeight=0;
                    for(Component c:target.getComponents()) if(c.isVisible()) {
                        Dimension d=c.getPreferredSize();
                        if(x>5 && x+d.width+5>width) { height+=rowHeight+3; x=5; rowHeight=0; }
                        x+=d.width+5; rowHeight=Math.max(rowHeight,d.height);
                    }
                    return new Dimension(width,height+rowHeight+3);
                }
            }
        });
        p.setOpaque(false); return p;
    }
    @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
    @Override public int getScrollableUnitIncrement(Rectangle r,int orientation,int direction) { return 24; }
    @Override public int getScrollableBlockIncrement(Rectangle r,int orientation,int direction) { return Math.max(24,r.height-24); }
    @Override public boolean getScrollableTracksViewportWidth() { return getParent()==null || getParent().getWidth()>=180; }
    @Override public boolean getScrollableTracksViewportHeight() { return false; }
    void resizeForWidth(int width) {
        setSize(Math.max(180,width),getHeight());
        for(Component child:getComponents()) child.invalidate();
        invalidate();
    }
    private static JLabel label(String s) { JLabel l=new JLabel(s); l.setForeground(new Color(220,226,232)); return l; }
    private void group(String title,Material[] entries,String[] keys,Consumer<Material> select,Runnable focus) {
        JPanel p=row(); p.add(label(title+":"));
        for(int i=0;i<entries.length;i++) {
            Material m=entries[i]; String name=m.name().toLowerCase(java.util.Locale.ROOT).replace('_',' '); name=Character.toUpperCase(name.charAt(0))+name.substring(1);
            JToggleButton b=button(name,new Swatch(m)); b.setToolTipText(name+" — "+keys[i]);
            b.addActionListener(e->{select.accept(m); focus.run();}); materials.put(m,b); p.add(b);
        }
        add(p);
    }
    private static JToggleButton button(String text,Icon icon) {
        JToggleButton b=new JToggleButton(text,icon) {
            @Override public Dimension getPreferredSize() {
                Dimension size=super.getPreferredSize();
                if(!(getIcon() instanceof Swatch) || getFont()==null) return size;
                Insets insets=getInsets(); FontMetrics metrics=getFontMetrics(getFont());
                int width=insets.left+insets.right+getIcon().getIconWidth()+getIconTextGap()+metrics.stringWidth(getText())+4;
                int height=insets.top+insets.bottom+Math.max(getIcon().getIconHeight(),metrics.getHeight())+4;
                return new Dimension(Math.max(size.width,width),Math.max(size.height,height));
            }
            @Override protected void paintComponent(Graphics graphics) {
                graphics.setColor(getBackground()); graphics.fillRect(0,0,getWidth(),getHeight());
                super.paintComponent(graphics);
            }
        };
        b.setContentAreaFilled(false); b.setFocusable(false); b.setForeground(new Color(220,226,232));
        b.setBackground(new Color(34,41,50)); return b;
    }
    void showState(Material material,CellTool tool,boolean fixed) {
        materials.forEach((m,b)-> { b.setEnabled(fixed || m==Material.STONE || !m.isFixedRock()); style(b,m==material); });
        tools.forEach((t,b)->style(b,t==tool));
    }
    JToggleButton materialButton(Material material) { return materials.get(material); }
    JToggleButton toolButton(CellTool tool) { return tools.get(tool); }
    private static void style(JToggleButton b,boolean selected) {
        if(Boolean.valueOf(selected).equals(b.getClientProperty("palette.selected")) && b.isSelected()==selected) return;
        b.putClientProperty("palette.selected",selected);
        b.setSelected(selected); b.setBackground(selected?new Color(46,83,67):new Color(34,41,50));
        b.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(selected?new Color(112,220,159):new Color(65,74,85)),BorderFactory.createEmptyBorder(5,6,5,6)));
    }
    private static final class Swatch implements Icon {
        private final Material material;
        Swatch(Material material) { this.material=material; }
        public int getIconWidth() { return 25; } public int getIconHeight() { return 25; }
        public void paintIcon(Component c,Graphics graphics,int x,int y) {
            Graphics2D g=(Graphics2D)graphics.create(); g.translate(x,y); g.setColor(new Color(Java2DRenderer.materialColor(material),true));
            if(material.category()==Material.Category.GRANULAR) {
                for(int row=0;row<4;row++) for(int col=0;col<4;col++) g.fillRect(2+col*6+(row%2)*2,2+row*6,4,4);
            } else {
                g.fillRect(2,3,21,19);
                if(material==Material.WOOD) { g.setColor(g.getColor().darker()); for(int i=6;i<22;i+=6) g.drawLine(i,3,i,21); }
                if(material==Material.WATER) { g.setColor(Color.CYAN); g.drawArc(3,5,9,5,0,180); g.drawArc(12,5,9,5,180,180); }
            }
            g.dispose();
        }
    }
}
