package miningsim;

import java.awt.Color;
import java.awt.Dimension;
import javax.swing.JProgressBar;

/** Display-only normalized state indicator, avoiding long multiplication overflow. */
final class ItemStateBar extends JProgressBar {
    ItemStateBar(long current, long maximum) {
        super(0, 1000);
        setValue((int)(1000.0 * current / maximum));
        setForeground(new Color(112,220,159)); setBackground(new Color(35,44,49));
        setBorderPainted(false); setAlignmentX(LEFT_ALIGNMENT);
        setPreferredSize(new Dimension(180,8)); setMaximumSize(new Dimension(Integer.MAX_VALUE,8));
    }
}
