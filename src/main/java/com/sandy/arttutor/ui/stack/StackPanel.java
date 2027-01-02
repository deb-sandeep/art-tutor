package com.sandy.arttutor.ui.stack;

import com.sandy.arttutor.model.Pin ;
import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.model.event.TutorEvent ;
import com.sandy.arttutor.ui.common.Icons ;
import com.sandy.arttutor.ui.common.Icons.Glyph ;
import com.sandy.arttutor.ui.common.Prefs ;
import com.sandy.arttutor.ui.stack.StackView.Above ;
import com.sandy.arttutor.ui.stack.StackView.Panes ;

import javax.swing.BorderFactory ;
import javax.swing.DefaultComboBoxModel ;
import javax.swing.JButton ;
import javax.swing.JComboBox ;
import javax.swing.JComponent ;
import javax.swing.JLabel ;
import javax.swing.JMenuItem ;
import javax.swing.JPanel ;
import javax.swing.JPopupMenu ;
import javax.swing.JSlider ;
import javax.swing.JToggleButton ;
import javax.swing.Timer ;
import java.awt.BorderLayout ;
import java.awt.Component ;
import java.awt.Container ;
import java.awt.Dimension ;
import java.awt.FlowLayout ;
import java.awt.Insets ;
import java.awt.Point ;
import java.awt.event.KeyEvent ;
import java.util.prefs.Preferences ;

/** The layer stack with its controls: the view goes in the display, {@link #controls} under it. */
public final class StackPanel {

    private static final String PREF_LOOK = "stackLook", PREF_DECKS = "decks" ;
    private static final int    MOST = 20 ;

    private final TutorModel  model ;
    private final Preferences prefs ;
    private final Runnable    onChange ;
    private final StackView   view ;
    private final DeckBar     bar ;
    private final JPanel      controls = new JPanel( new BorderLayout() ) ;
    private final JToggleButton front  = toggle( "Front", "See the painting from the front, or turn the stack to the side again (T)" ),
                                only   = toggle( "Only this pane", "See just the paint that was added in this step (S)" ),
                                ghost  = toggle( "Over what was there", "Under a single pane, faintly show the painting it was added to" ),
                                sketch = toggle( "Sketch", "The paper at the bottom shows the first stage, or is white" ) ;
    private final JButton       off = Icons.iconOnly( new JButton(), Glyph.MINUS ), on = Icons.iconOnly( new JButton(), Glyph.PLUS ),
                                all = new JButton( "All panes" ), reset = new JButton( "Reset view" ), merge = new JButton( "Merge" ) ;
    private final JToggleButton sections = toggle( "Merge finished sections", "As soon as you are past the last pane of a group, its panes become one" ) ;
    private final JComboBox<String> most = new JComboBox<>() ;
    private final JComboBox<Panes> kind  = new JComboBox<>() ;
    private final JComboBox<Above> above = new JComboBox<>( Above.values() ) ;
    private final JSlider       spread = new JSlider( 0, 100 ), fade = new JSlider( 0, (int) ( StackView.MAX_FADE * 10 ) ) ;
    private final JLabel        lasts = new JLabel( "0.0 s" ) ;
    private final Timer         save = new Timer( 400, e -> save() ) ;
    private String              toSave, deck = "" ;     // the tutorial whose arrangement is still to be saved, and that
    private boolean             showing ;      // the controls are being set from the view
    private java.util.List<com.sandy.arttutor.core.Tutorial.Picture> stages = java.util.List.of() ;      // those in the deck
    private boolean             stale = true ; // the deck was changed while it wasn't seen

    /** @param onChange called when the title or the zoom may be others */
    public StackPanel( TutorModel model, Preferences prefs, Runnable onChange ) {
        this.model    = model ;
        this.prefs    = prefs ;
        this.onChange = onChange ;
        view = new StackView( model, this::changed ) ;
        bar  = new DeckBar( view ) ;
        view.setVisible( false ) ;
        view.setLookText( prefs.get( PREF_LOOK, "" ) ) ;
        view.setComponentPopupMenu( menu( view ) ) ;
        bar.setComponentPopupMenu( menu( bar ) ) ;
        save.setRepeats( false ) ;

        off.setToolTipText( "Take the uppermost pane off (, or scroll up)" ) ;
        on.setToolTipText( "Put the next pane on (. or scroll down)" ) ;
        off.addActionListener( e -> view.walk( -1 ) ) ;
        on.addActionListener( e -> view.walk( 1 ) ) ;
        front.addActionListener( e -> view.setFront( front.isSelected() ) ) ;
        only.addActionListener( e -> view.setOnly( only.isSelected() ) ) ;
        ghost.addActionListener( e -> view.setGhost( ghost.isSelected() ) ) ;
        sketch.addActionListener( e -> view.setSketch( sketch.isSelected() ) ) ;
        all.setFocusable( false ) ;
        all.setToolTipText( "Put back the panes that were taken off at the bottom or hidden" ) ;
        all.addActionListener( e -> view.showAll() ) ;
        reset.setFocusable( false ) ;
        reset.setToolTipText( "Put the stack back in the middle, at its first angle and size (0). The panes stay as they are." ) ;
        reset.addActionListener( e -> view.resetView() ) ;
        merge.setFocusable( false ) ;
        merge.setToolTipText( "Make one pane of those chosen (M). Click the first in the strip, and ⇧-click the last." ) ;
        merge.addActionListener( e -> view.joinChosen() ) ;
        sections.addActionListener( e -> view.setSections( sections.isSelected() ) ) ;
        most.addItem( "All" ) ;
        for( int i = 1; i <= MOST; i++ ) most.addItem( String.valueOf( i ) ) ;
        most.setFocusable( false ) ;
        most.setMaximumRowCount( MOST + 1 ) ;
        most.setToolTipText( "How many of the latest panes stand apart. All before them are merged into one pane behind them, and at the end the last ones too, one by one." ) ;
        most.addActionListener( e -> {
            if( !showing ) view.setMost( most.getSelectedIndex() ) ;
        } ) ;
        kind.setFocusable( false ) ;
        kind.setToolTipText( "How the stages are put on panes. Right-click a pane to split it into its stages, or to merge it with others." ) ;
        kind.addActionListener( e -> {
            if( !showing && kind.getSelectedItem() != null ) view.setKind( (Panes) kind.getSelectedItem() ) ;
        } ) ;
        above.setFocusable( false ) ;
        above.setToolTipText( "What is seen of the panes above the one you stand on" ) ;
        above.addActionListener( e -> {
            if( !showing ) view.setAbove( (Above) above.getSelectedItem() ) ;
        } ) ;
        spread.setFocusable( false ) ;
        spread.setPreferredSize( new Dimension( 110, spread.getPreferredSize().height ) ) ;
        spread.setToolTipText( "How far the panes stand apart" ) ;
        spread.addChangeListener( e -> {
            if( !showing ) view.setSpread( StackView.MIN_SPREAD * Math.pow( StackView.MAX_SPREAD / StackView.MIN_SPREAD, spread.getValue() / 100.0 ) ) ;
        } ) ;

        fade.setFocusable( false ) ;
        fade.setPreferredSize( new Dimension( 110, fade.getPreferredSize().height ) ) ;
        fade.setToolTipText( "How long a pane takes to fade in or out. While playing, never longer than each stage is shown." ) ;
        fade.addChangeListener( e -> {
            if( !showing ) view.setFade( fade.getValue() / 10.0 ) ;
        } ) ;
        lasts.setPreferredSize( lasts.getPreferredSize() ) ;
        JPanel fading = named( "Fade:", fade ) ;
        fading.add( lasts, BorderLayout.EAST ) ;

        JPanel row = new JPanel( new Wrapping() ) ;
        for( Component c : new Component[]{ off, on, front, reset, only, ghost, sketch, named( "Panes:", kind ), merge, sections, named( "Keep apart:", most ), named( "Above:", above ), named( "Apart:", spread ), fading, all } ) row.add( c ) ;
        controls.setBorder( BorderFactory.createEmptyBorder( 4, 4, 2, 4 ) ) ;
        controls.addComponentListener( new java.awt.event.ComponentAdapter() {
            @Override
            public void componentResized( java.awt.event.ComponentEvent e ) {
                row.revalidate() ;                // it may take more rows now, or fewer
            }
        } ) ;
        controls.add( bar, BorderLayout.NORTH ) ;
        controls.add( row, BorderLayout.CENTER ) ;

        model.addListener( e -> {
            if( e instanceof TutorEvent.TutorialOpened ) {
                stale = true ;
                refill() ;
            }
            else if( e instanceof TutorEvent.GroupsChanged || e instanceof TutorEvent.BookmarksChanged ) {
                boolean other = !model.getStages().equals( stages ) ;       // some were deleted: the deck is found again by their times
                if( !view.isVisible() || other ) stale = true ;
                if( stale ) refill() ;
                else        view.refill() ;
            }
            else if( e instanceof TutorEvent.PictureChanged && view.isVisible() ) {
                view.follow() ;
                changed() ;
            }
        } ) ;
        changed() ;
    }

    private static JPanel named( String name, JComponent c ) {
        JPanel p = new JPanel( new BorderLayout( 4, 0 ) ) ;
        p.setBorder( BorderFactory.createEmptyBorder( 0, 6, 0, 0 ) ) ;
        p.add( new JLabel( name ), BorderLayout.WEST ) ;
        p.add( c, BorderLayout.CENTER ) ;
        return p ;
    }

    private static JToggleButton toggle( String text, String tip ) {
        JToggleButton b = new JToggleButton( text ) ;
        b.setToolTipText( tip ) ;
        b.setFocusable( false ) ;
        b.setMargin( new Insets( 2, 8, 2, 8 ) ) ;
        return b ;
    }

    public StackView  view()     { return view ; }
    public JComponent controls() { return controls ; }

    /** Nothing is made while it isn't seen. */
    public void setVisible( boolean b ) {
        controls.setVisible( b ) ;
        if( b == view.isVisible() ) return ;
        view.setVisible( b ) ;
        refill() ;
    }

    private void refill() {
        if( !view.isVisible() || !stale ) return ;
        if( toSave != null ) save() ;             // before it is read again
        stale  = false ;
        stages = model.getStages() ;
        if( model.getOpen() == null ) view.refill() ;
        else view.setText( prefs.node( PREF_DECKS ).get( Prefs.key( model.getOpen().folder() ), "" ) ) ;
    }

    private void changed() {
        if( bar == null ) return ;                // still being made
        showing = true ;
        boolean own = view.getKind() == Panes.OWN ;
        if( kind.getItemCount() != ( own ? 3 : 2 ) ) {
            kind.setModel( new DefaultComboBoxModel<>( own ? Panes.values() : new Panes[]{ Panes.STAGES, Panes.GROUPS } ) ) ;
        }
        kind.setSelectedItem( view.getKind() ) ;
        above.setSelectedItem( view.getAbove() ) ;
        above.setEnabled( !view.isOnly() ) ;
        spread.setValue( (int) Math.round( 100 * Math.log( view.getSpread() / StackView.MIN_SPREAD ) / Math.log( StackView.MAX_SPREAD / StackView.MIN_SPREAD ) ) ) ;
        fade.setValue( (int) Math.round( view.getFade() * 10 ) ) ;
        lasts.setText( fade.getValue() == 0 ? "off" : fade.getValue() / 10.0 + " s" ) ;
        spread.setEnabled( !view.isFront() && !view.isOnly() ) ;
        front.setSelected( view.isFront() ) ;
        only.setSelected( view.isOnly() ) ;
        ghost.setSelected( view.isGhost() ) ;
        ghost.setEnabled( view.isOnly() ) ;
        sketch.setSelected( view.isSketch() ) ;
        sketch.setEnabled( !view.isOnly() ) ;
        all.setEnabled( !view.isWhole() ) ;
        merge.setEnabled( view.countChosen() > 1 ) ;
        merge.setText( view.countChosen() > 1 ? "Merge " + view.countChosen() : "Merge" ) ;
        sections.setSelected( view.isSections() ) ;
        sections.setEnabled( !view.isOnly() && ( view.isSections() || view.getPanes().stream().anyMatch( p -> p.group() != null ) ) ) ;
        most.setSelectedIndex( Math.min( MOST, view.getMost() ) ) ;
        most.setEnabled( !view.isOnly() ) ;
        reset.setEnabled( view.isMovedAway() ) ;
        off.setEnabled( view.canWalk( -1 ) ) ;
        on.setEnabled( view.canWalk( 1 ) ) ;
        showing = false ;
        bar.repaint() ;
        onChange.run() ;
        if( !view.isVisible() || stale || model.getOpen() == null ) return ;
        if( toSave != null && !toSave.equals( Prefs.key( model.getOpen().folder() ) ) ) save() ;       // the one before, if it still waits
        toSave = Prefs.key( model.getOpen().folder() ) ;
        deck   = view.toText() ;
        save.restart() ;
    }

    private void save() {
        prefs.put( PREF_LOOK, view.lookText() ) ;
        if( toSave != null && deck.length() <= Preferences.MAX_VALUE_LENGTH ) prefs.node( PREF_DECKS ).put( toSave, deck ) ;
        toSave = null ;
        Prefs.flush( prefs ) ;
    }

    /** A plain key while the stack is seen. @return true if it was for the stack */
    public boolean key( int code ) {
        switch( code ) {
            case KeyEvent.VK_PERIOD -> view.walk( 1 ) ;
            case KeyEvent.VK_COMMA  -> view.walk( -1 ) ;
            case KeyEvent.VK_M      -> view.joinChosen() ;
            case KeyEvent.VK_T      -> view.setFront( !view.isFront() ) ;
            case KeyEvent.VK_S      -> view.setOnly( !view.isOnly() ) ;
            case KeyEvent.VK_H      -> {
                int i = view.getChosen() >= 0 ? view.getChosen() : view.standing() - 1 ;
                if( i >= 0 ) view.setHidden( i, !view.isHidden( i ) ) ;
            }
            default -> { return false ; }
        }
        return true ;
    }

    /** For Esc. @return true if there was something to stop */
    public boolean stop() {
        if( view.getChosen() >= 0 ) view.choose( -1 ) ;
        else if( view.isOnly() )    view.setOnly( false ) ;
        else return false ;
        return true ;
    }

    /** About the pane under the pointer, or else the one the user stands on. */
    private JPopupMenu menu( JComponent over ) {
        return new JPopupMenu() {
            @Override
            public void show( Component c, int x, int y ) {
                int at = over == bar ? bar.cell( x ) : view.at( new Point( x, y ) ), i = at >= 0 ? at : view.standing() - 1 ;
                removeAll() ;
                if( i >= 0 ) {
                    if( !view.isChosen( i ) ) view.choose( i ) ;
                    JMenuItem title = add( "Pane " + ( i + 1 ) + " · " + view.about( i ) ) ;
                    title.setEnabled( false ) ;
                    addSeparator() ;
                    add( "Stand on it: take off the panes above" ).addActionListener( e -> view.standAt( i ) ) ;
                    add( "Take off the panes below it" ).addActionListener( e -> view.setFloor( i ) ) ;
                    add( "See only this pane" ).addActionListener( e -> {
                        view.standAt( i ) ;
                        view.setOnly( true ) ;
                    } ) ;
                    add( view.isHidden( i ) ? "Show it again" : "Hide it" ).addActionListener( e -> view.setHidden( i, !view.isHidden( i ) ) ) ;
                    addSeparator() ;
                    int n = view.getDeck().steps( view.getPanes().get( i ) ).size() ;
                    JMenuItem open = add( n > 1 ? "Split it into its " + n + " stages" : "Split it into its stages" ), join = add( "Merge it with the pane below" ) ;
                    open.setEnabled( n > 1 ) ;
                    open.addActionListener( e -> view.open( i ) ) ;
                    join.setEnabled( view.getDeck().canJoin( view.getPanes().get( i ) ) ) ;
                    join.addActionListener( e -> view.join( i ) ) ;
                    int[] s = view.section( i ) ;
                    JMenuItem whole = add( view.getPanes().get( i ).group() == null ? "Merge its section" : "Merge the section “" + view.getPanes().get( i ).group() + "”" ) ;
                    whole.setEnabled( s[1] > s[0] ) ;
                    whole.addActionListener( e -> view.join( s[0], s[1] ) ) ;
                    if( view.countChosen() > 1 ) add( "Merge the " + view.countChosen() + " panes chosen" ).addActionListener( e -> view.joinChosen() ) ;
                    addSeparator() ;
                }
                JMenuItem back = add( "Put all panes back" ) ;
                back.setEnabled( !view.isWhole() ) ;
                back.addActionListener( e -> view.showAll() ) ;
                add( view.isFront() ? "Turn to the side" : "Turn to the front" ).addActionListener( e -> view.setFront( !view.isFront() ) ) ;
                add( "Reset view" ).addActionListener( e -> view.resetView() ) ;
                addSeparator() ;
                add( "Open the front view in a small window" ).addActionListener( e -> model.pin( Pin.FOLLOWING ) ) ;
                super.show( c, x, y ) ;
            }
        } ;
    }

    /** A row that goes on in another when there isn't room. */
    private static final class Wrapping extends FlowLayout {

        Wrapping() {
            super( FlowLayout.CENTER, 4, 3 ) ;
        }

        @Override
        public Dimension preferredLayoutSize( Container t ) {
            int room = t.getParent() == null || t.getParent().getWidth() == 0 ? Integer.MAX_VALUE : t.getParent().getWidth() - 12 ;
            int x = 0, high = 0, all = getVgap(), wide = 0 ;
            for( Component c : t.getComponents() ) {
                Dimension d = c.getPreferredSize() ;
                if( x > 0 && x + d.width + getHgap() > room ) {
                    all += high + getVgap() ;
                    x = high = 0 ;
                }
                x   += d.width + getHgap() ;
                wide = Math.max( wide, x ) ;
                high = Math.max( high, d.height ) ;
            }
            return new Dimension( wide, all + high + getVgap() ) ;
        }

        @Override
        public Dimension minimumLayoutSize( Container t ) {
            return new Dimension( 100, preferredLayoutSize( t ).height ) ;
        }
    }
}
