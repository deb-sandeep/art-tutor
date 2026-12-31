package com.sandy.arttutor.ui;

import com.sandy.arttutor.ui.common.Icons ;
import com.sandy.arttutor.ui.common.Icons.Glyph ;
import com.sandy.arttutor.ui.common.Prefs ;
import com.sandy.arttutor.ui.common.SectionPanel ;
import com.sandy.arttutor.ui.common.UserSplit ;

import javax.swing.BorderFactory ;
import javax.swing.BoxLayout ;
import javax.swing.JButton ;
import javax.swing.JComponent ;
import javax.swing.JLabel ;
import javax.swing.JPanel ;
import javax.swing.JSplitPane ;
import javax.swing.SwingUtilities ;
import javax.swing.UIManager ;
import java.awt.BorderLayout ;
import java.awt.Cursor ;
import java.awt.Dimension ;
import java.awt.Font ;
import java.awt.FontMetrics ;
import java.awt.Graphics ;
import java.awt.Graphics2D ;
import java.awt.RenderingHints ;
import java.awt.event.ComponentAdapter ;
import java.awt.event.ComponentEvent ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.util.EnumMap ;
import java.util.Map ;
import java.util.prefs.Preferences ;

/**
 * The window's three panes side by side. Each has buttons in its header to
 * minimise it to a narrow strip, hide it, or maximise it over the others;
 * the space it leaves goes to the rest. The sizes the user gives the panes
 * are kept through all of that.
 */
class Panes extends JPanel {

    enum Pane { LIBRARY, PAINTINGS, DISPLAY }

    enum State { NORMAL, MINIMIZED, HIDDEN }

    private static final String PREF_LIBRARY_WIDTH = "libraryWidth", PREF_PAINTINGS = "paintingsFraction",
            PREF_STATE = "pane.", PREF_MAXIMIZED = "maximizedPane" ;
    private static final int GAP = 8, STRIP = 34, MIN_WIDTH = 210 ;

    private final Map<Pane, SectionPanel> panels  = new EnumMap<>( Pane.class ) ;
    private final Map<Pane, State>        states  = new EnumMap<>( Pane.class ) ;
    private final Map<Pane, JButton>      maximizers = new EnumMap<>( Pane.class ) ;
    private final Runnable onChange ;

    private Pane       maximized ;          // null for none; the others keep their states meanwhile
    private int        libraryWidth ;
    private double     paintingsFraction ;  // of what the paintings and the display have together
    private JSplitPane outer ;              // tutorials | the rest; null while either has no pane open
    private JSplitPane inner ;              // paintings | display

    /** @param onChange called when a pane was opened, closed or resized by the user */
    Panes( SectionPanel library, SectionPanel paintings, SectionPanel display, Preferences prefs, Runnable onChange ) {
        super( new BorderLayout() ) ;
        this.onChange = onChange ;
        panels.put( Pane.LIBRARY, library ) ;
        panels.put( Pane.PAINTINGS, paintings ) ;
        panels.put( Pane.DISPLAY, display ) ;
        load( prefs ) ;
        library.setMinimumSize( new Dimension( MIN_WIDTH, 80 ) ) ;
        paintings.setMinimumSize( new Dimension( MIN_WIDTH, 80 ) ) ;
        for( Pane p : Pane.values() ) panels.get( p ).addHeaderControl( buttons( p ) ) ;
        setBorder( BorderFactory.createEmptyBorder( GAP, GAP, GAP, GAP ) ) ;
        setFocusable( true ) ;
        addComponentListener( new ComponentAdapter() {
            @Override
            public void componentResized( ComponentEvent e ) {
                applySizes() ;
            }
        } ) ;
        arrange() ;
    }

    private void load( Preferences prefs ) {
        libraryWidth      = Math.max( MIN_WIDTH, prefs.getInt( PREF_LIBRARY_WIDTH, 260 ) ) ;
        paintingsFraction = Math.max( 0.08, Math.min( 0.9, prefs.getDouble( PREF_PAINTINGS, 0.32 ) ) ) ;
        for( Pane p : Pane.values() ) states.put( p, Prefs.getEnum( prefs, PREF_STATE + p, State.NORMAL ) ) ;
        maximized = Prefs.parseEnum( Pane.class, prefs.get( PREF_MAXIMIZED, null ), null ) ;
    }

    void save( Preferences prefs ) {
        prefs.putInt( PREF_LIBRARY_WIDTH, libraryWidth ) ;
        prefs.putDouble( PREF_PAINTINGS, paintingsFraction ) ;
        states.forEach( ( p, s ) -> prefs.put( PREF_STATE + p, s.name() ) ) ;
        prefs.put( PREF_MAXIMIZED, maximized == null ? "" : maximized.name() ) ;
    }

    // ---------------- What the user can do ----------------

    /** Minimises, hides or opens a pane. It makes the others visible again if one was maximised. */
    void set( Pane p, State s ) {
        states.put( p, s ) ;
        maximized = null ;
        changed() ;
    }

    /** Maximises a pane over the others, or puts them all back as they were. */
    void toggleMaximized( Pane p ) {
        maximized = maximized == p ? null : p ;
        if( maximized != null ) states.put( p, State.NORMAL ) ;     // so it stays open when restored
        changed() ;
    }

    /** Hides a pane that can be seen, even as a strip; shows one that can't. */
    void toggle( Pane p ) {
        if( isSeen( p ) )                             set( p, State.HIDDEN ) ;
        else if( states.get( p ) != State.HIDDEN )    set( p, states.get( p ) ) ;     // only covered by a maximised one
        else                                          set( p, State.NORMAL ) ;
    }

    void showAll() {
        for( Pane p : Pane.values() ) states.put( p, State.NORMAL ) ;
        maximized = null ;
        changed() ;
    }

    boolean isSeen( Pane p ) {
        return maximized != null ? maximized == p : states.get( p ) != State.HIDDEN ;
    }

    boolean isMaximized( Pane p ) {
        return maximized == p ;
    }

    State state( Pane p ) {
        return states.get( p ) ;
    }

    private boolean isOpen( Pane p ) {
        return maximized != null ? maximized == p : states.get( p ) == State.NORMAL ;
    }

    private void changed() {
        arrange() ;
        onChange.run() ;
    }

    // ---------------- Buttons and strips ----------------

    private JComponent buttons( Pane p ) {
        JButton max = button( "Maximise", Glyph.MAXIMIZE, () -> toggleMaximized( p ) ) ;
        maximizers.put( p, max ) ;
        JPanel b = new JPanel() ;
        b.setLayout( new BoxLayout( b, BoxLayout.X_AXIS ) ) ;
        b.setOpaque( false ) ;
        b.add( button( "Minimise", Glyph.MINIMIZE, () -> set( p, State.MINIMIZED ) ) ) ;
        b.add( max ) ;
        b.add( button( "Hide (bring back from the View menu)", Glyph.CLOSE, () -> set( p, State.HIDDEN ) ) ) ;
        return b ;
    }

    private static JButton button( String text, Glyph g, Runnable r ) {
        JButton b = Icons.iconOnly( new JButton( text ), g ) ;
        b.addActionListener( e -> r.run() ) ;
        return b ;
    }

    /** A minimised pane: its buttons and its name, read from top to bottom. A click anywhere opens it. */
    private JComponent strip( Pane p ) {
        JPanel s = new JPanel() {
            @Override
            protected void paintComponent( Graphics g0 ) {
                super.paintComponent( g0 ) ;
                Graphics2D g = (Graphics2D) g0.create() ;
                g.setRenderingHint( RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON ) ;
                g.setFont( getFont().deriveFont( Font.BOLD ) ) ;
                g.setColor( UIManager.getColor( "Label.foreground" ) ) ;
                FontMetrics f = g.getFontMetrics() ;
                int y = getComponent( getComponentCount() - 1 ).getY() + getComponent( getComponentCount() - 1 ).getHeight() + 12 ;
                g.translate( ( getWidth() - f.getHeight() ) / 2.0 + f.getDescent(), y ) ;
                g.rotate( Math.PI / 2 ) ;
                g.drawString( panels.get( p ).getTitle(), 0, 0 ) ;
                g.dispose() ;
            }
        } ;
        s.setLayout( new BoxLayout( s, BoxLayout.Y_AXIS ) ) ;
        s.setBorder( BorderFactory.createCompoundBorder( BorderFactory.createLineBorder( UIManager.getColor( "Component.borderColor" ) ),
                                                         BorderFactory.createEmptyBorder( 6, 0, 6, 0 ) ) ) ;
        for( JButton b : new JButton[]{ button( "Restore", Glyph.RESTORE, () -> set( p, State.NORMAL ) ),
                                        button( "Maximise", Glyph.MAXIMIZE, () -> toggleMaximized( p ) ),
                                        button( "Hide (bring back from the View menu)", Glyph.CLOSE, () -> set( p, State.HIDDEN ) ) } ) {
            b.setAlignmentX( 0.5f ) ;
            s.add( b ) ;
        }
        s.setToolTipText( "Restore " + panels.get( p ).getTitle() ) ;
        s.setCursor( Cursor.getPredefinedCursor( Cursor.HAND_CURSOR ) ) ;
        s.addMouseListener( new MouseAdapter() {
            @Override
            public void mousePressed( MouseEvent e ) {
                set( p, State.NORMAL ) ;
            }
        } ) ;
        s.setPreferredSize( new Dimension( STRIP, 100 ) ) ;
        s.setMaximumSize( new Dimension( STRIP, Integer.MAX_VALUE ) ) ;
        return s ;
    }

    // ---------------- Layout ----------------

    /** Puts the panes side by side, from right to left: open ones in splits, minimised ones as strips in their places. */
    private void arrange() {
        outer = inner = null ;
        JComponent rest = null ;            // what is to the right so far, once a pane in it is open
        JPanel     row  = null ;            // … or only strips
        for( Pane p : new Pane[]{ Pane.DISPLAY, Pane.PAINTINGS, Pane.LIBRARY } ) {
            if( isOpen( p ) ) {
                SectionPanel panel = panels.get( p ) ;
                if( rest != null ) {
                    UserSplit s = new UserSplit( panel, rest, this::rememberSizes ) ;
                    if( p == Pane.LIBRARY ) outer = s ;
                    else                    inner = s ;
                    rest = s ;
                }
                else rest = row == null ? panel : beside( panel, row, BorderLayout.EAST ) ;
            }
            else if( maximized == null && states.get( p ) == State.MINIMIZED ) {
                if( rest != null ) rest = beside( rest, strip( p ), BorderLayout.WEST ) ;
                else {
                    JPanel r = new JPanel() ;
                    r.setLayout( new BoxLayout( r, BoxLayout.X_AXIS ) ) ;
                    r.add( strip( p ) ) ;
                    if( row != null ) {
                        r.add( javax.swing.Box.createHorizontalStrut( GAP ) ) ;
                        r.add( row ) ;
                    }
                    row = r ;
                }
            }
        }
        removeAll() ;
        if( rest != null ) add( rest, BorderLayout.CENTER ) ;
        else {
            if( row != null ) add( row, BorderLayout.WEST ) ;
            add( new JLabel( row != null ? "Click a strip to open its pane" : "Every pane is hidden. Bring them back from the View menu.", JLabel.CENTER ),
                 BorderLayout.CENTER ) ;
        }
        maximizers.forEach( ( p, b ) -> {
            b.setText( isMaximized( p ) ? "Restore" : "Maximise" ) ;
            b.setIcon( Icons.of( isMaximized( p ) ? Glyph.RESTORE : Glyph.MAXIMIZE ) ) ;
        } ) ;
        revalidate() ;
        repaint() ;
        applySizes() ;
        // The player's keys go on working whichever pane went away
        if( isOpen( Pane.DISPLAY ) ) panels.get( Pane.DISPLAY ).requestFocusInWindow() ;
        else                         requestFocusInWindow() ;
    }

    private static JPanel beside( JComponent main, JComponent side, String where ) {
        JPanel p = new JPanel( new BorderLayout( GAP, 0 ) ) ;
        p.add( main, BorderLayout.CENTER ) ;
        p.add( side, where ) ;
        return p ;
    }

    /** Puts the user's sizes on the splits, as far as they fit; the paintings keep their share when the window is resized. */
    private void applySizes() {
        if( getWidth() == 0 ) return ;             // not on screen yet; sized once it is
        validate() ;
        if( outer != null ) {
            int room = outer.getWidth() - outer.getDividerSize() - outer.getRightComponent().getMinimumSize().width ;
            outer.setDividerLocation( Math.max( MIN_WIDTH, Math.min( libraryWidth, room ) ) ) ;
            outer.validate() ;
        }
        if( inner != null ) {
            inner.setDividerLocation( (int) Math.round( inner.getWidth() * paintingsFraction ) ) ;
            inner.validate() ;
        }
    }

    /** The user dragged a divider: that is how wide the panes are to be from now on. */
    private void rememberSizes() {
        if( outer != null && outer.getWidth() > 0 ) libraryWidth = outer.getDividerLocation() ;
        if( inner != null && inner.getWidth() > 0 ) paintingsFraction = inner.getDividerLocation() / (double) inner.getWidth() ;
        onChange.run() ;
    }

    /** A pane that isn't on screen misses the change of theme, and strips are drawn in the old one's colours. */
    void themeChanged() {
        for( SectionPanel p : panels.values() ) SwingUtilities.updateComponentTreeUI( p ) ;
        arrange() ;
    }
}
