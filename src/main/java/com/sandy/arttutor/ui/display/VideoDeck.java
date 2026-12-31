package com.sandy.arttutor.ui.display;

import com.sandy.arttutor.core.Pt ;
import com.sandy.arttutor.core.Quad ;
import com.sandy.arttutor.core.Tutorial.Picture ;
import com.sandy.arttutor.media.Video ;
import com.sandy.arttutor.media.VideoPlayer ;
import com.sandy.arttutor.model.Shown ;
import com.sandy.arttutor.model.TutorModel ;
import com.sandy.arttutor.model.event.TutorEvent ;
import com.sandy.arttutor.ui.common.ImageStore ;
import com.sandy.arttutor.ui.common.LatestTask ;
import com.sandy.arttutor.ui.common.PictureView.Zone ;
import com.sandy.arttutor.ui.common.Pinch ;
import com.sandy.arttutor.ui.common.Prefs ;
import com.sandy.arttutor.ui.theme.UiKeys ;

import javax.swing.AbstractAction ;
import javax.swing.JComponent ;
import javax.swing.JFrame ;
import javax.swing.JPanel ;
import javax.swing.KeyStroke ;
import javax.swing.SwingUtilities ;
import javax.swing.Timer ;
import java.awt.BorderLayout ;
import java.awt.Dimension ;
import java.awt.GraphicsConfiguration ;
import java.awt.GraphicsDevice ;
import java.awt.GraphicsEnvironment ;
import java.awt.Point ;
import java.awt.Rectangle ;
import java.awt.event.ActionEvent ;
import java.awt.event.ComponentAdapter ;
import java.awt.event.ComponentEvent ;
import java.awt.event.KeyEvent ;
import java.awt.event.MouseAdapter ;
import java.awt.event.MouseEvent ;
import java.awt.event.WindowAdapter ;
import java.awt.event.WindowEvent ;
import java.awt.image.BufferedImage ;
import java.io.File ;
import java.util.List ;
import java.util.concurrent.atomic.AtomicReference ;
import java.util.function.DoubleConsumer ;
import java.util.function.Supplier ;
import java.util.prefs.Preferences ;

/**
 * The tutorial's video: its player, controls and the places it can be shown
 * in. The display panel makes room for {@link #screen}, {@link #small} and
 * {@link #bar}; the separate window is looked after here. Moving from one
 * place to another doesn't interrupt the video.
 */
class VideoDeck {

    private static final int    WIDTH = 1920 ;
    private static final String PREF_VOLUME = "videoVolume", PREF_PAINTING_ONLY = "videoPaintingOnly", PREF_PLACE = "videoPlace",
            PREF_FOLLOW = "videoFollowsStages", PREF_STOP = "videoStopsAtFrames", PREF_SPEED = "videoSpeed", PREF_LEAD = "videoMovesDisplay", PREF_SMALL = "videoSmallWindow", PREF_BOUNDS = "videoWindow" ;

    private static final List<Double> SPEEDS = List.of( 0.25, 0.5, 0.75, 1.0, 1.25, 1.5, 2.0 ) ;

    private final TutorModel       model ;
    private final Preferences      prefs ;
    private final Supplier<Zone>   zone ;
    private final Runnable         onArranged ;
    private final DoubleConsumer   onTime ;
    private final ZoomView         screen ;
    private final PictureInPicture small ;
    private final VideoBar         bar ;
    private final LatestTask<Video.Info> look = new LatestTask<>( false ) ;
    private final Timer            jump = new Timer( 180, e -> seek( this.start ) ) ;     // not for each stage while running through them
    private JFrame      window ;
    private VideoPlace  place ;
    private boolean     on, playing, ended, fresh ;
    private VideoPlayer player ;               // null until the file has been looked at
    private Video.Info  size ;
    private double      start, time, playedFrom ;
    private boolean     leading ;              // the stage on display follows the video
    private boolean     moving ;               // it is doing so just now, so that isn't the user choosing one
    private int         ledTo = -1 ;           // the stage last reached while leading
    private int         cut = -1 ;             // the stage it is cut like now
    private boolean     stopping ;             // pause at each frame
    private boolean     stale ;                // paused at another speed than is set now

    /**
     * @param zone       gives the focus zone, as a part of the stages
     * @param onLook     called when the user zooms or moves the video in the display
     * @param onArranged called when the video has come, gone or moved to another place
     * @param onTime     takes the moment it is at, as it plays; NaN when it goes
     */
    VideoDeck( TutorModel model, ImageStore store, Preferences prefs, Supplier<Zone> zone, Runnable onLook, Runnable onArranged, DoubleConsumer onTime ) {
        this.model      = model ;
        this.prefs      = prefs ;
        this.zone       = zone ;
        this.onArranged = onArranged ;
        this.onTime     = onTime ;
        stopping = prefs.getBoolean( PREF_STOP, false ) ;
        leading  = prefs.getBoolean( PREF_LEAD, false ) ;
        place  = Prefs.getEnum( prefs, PREF_PLACE, VideoPlace.DISPLAY ) ;
        screen = new ZoomView( store, onLook, null ) ;
        screen.setVisible( false ) ;
        small  = new PictureInPicture( store, savedPlace(), this::savePlace, () -> {}, this::close, List.of() ) ;
        small.setVisible( false ) ;
        small.setOpaque( true ) ;              // it covers all behind it, which then needn't be painted for each picture
        bar    = new VideoBar( controls(), prefs.getDouble( PREF_VOLUME, 1 ), prefs.getBoolean( PREF_PAINTING_ONLY, true ), prefs.getBoolean( PREF_FOLLOW, true ), stopping, leading ) ;
        bar.setSpeed( speed() ) ;
        jump.setRepeats( false ) ;
        MouseAdapter click = new MouseAdapter() {
            @Override
            public void mouseClicked( MouseEvent e ) {
                boolean onBar = e.getComponent() == small && !small.pansFrom( e.getPoint() ) ;
                if( e.getButton() == MouseEvent.BUTTON1 && !onBar && !view().isSelecting() ) togglePlay() ;
            }
        } ;
        screen.addMouseListener( click ) ;
        small.addMouseListener( click ) ;
        model.addListener( e -> {
            if( e instanceof TutorEvent.TutorialOpened ) close() ;
            else if( e instanceof TutorEvent.PictureChanged c && on ) {
                if( c.shown() == Shown.STAGE ) stageChosen() ;
                else if( place == VideoPlace.DISPLAY ) close() ;
            }
        } ) ;
    }

    ZoomView         screen() { return screen ; }
    PictureInPicture small()  { return small ; }
    VideoBar         bar()    { return bar ; }
    VideoPlace       place()  { return place ; }
    boolean          isOn()   { return on ; }

    /** True if the video is on, and there. */
    boolean isIn( VideoPlace p ) {
        return on && place == p ;
    }

    private ZoomView view() {
        return place == VideoPlace.SMALL ? small : screen ;
    }

    void setPanning( boolean b ) {
        screen.setPanning( b ) ;
        small.setPanning( b ) ;
    }

    void zoom( int steps )  { view().zoom( steps ) ; }
    void resetView()        { view().setLook( ZoomView.Look.WHOLE ) ; }

    /** The next drag over the video marks the area to zoom in on. */
    void chooseArea()       { view().setSelecting( on ) ; }

    /** @return true if an area was being chosen */
    boolean stopChoosing() {
        boolean was = view().isSelecting() ;
        if( was ) view().setSelecting( false ) ;
        return was ;
    }

    // ---------------- Coming, going and moving ----------------

    void toggle() {
        if( on ) close() ;
        else     play() ;
    }

    /** Plays from the moment of the picture on display, opening the video if need be. */
    void play() {
        Picture p = model.picture( model.getShown() ).orElse( null ) ;
        File file = model.videoFile().orElse( null ) ;
        if( p == null || file == null ) return ;
        start = p.time() ;
        jump.stop() ;
        if( on && player != null ) {
            setPlaying( true ) ;
            seek( start ) ;
            return ;
        }
        if( place == VideoPlace.DISPLAY ) model.pause() ;
        on    = true ;
        fresh = true ;
        size  = null ;
        for( ZoomView v : new ZoomView[]{ screen, small } ) {
            v.setMessage( "Opening the video…" ) ;
            v.setSelecting( false ) ;
            v.setLook( ZoomView.Look.WHOLE ) ;
        }
        bar.setPaintingOnlyPossible( stageQuad() != null ) ;
        arrange() ;
        look.start( file, c -> Video.look( file ), i -> begin( file, i ), e -> view().setMessage( "The video can't be played.\n" + e.getMessage() ) ) ;
    }

    private void begin( File file, Video.Info i ) {
        size = i ;
        followZone() ;
        bar.setDuration( i.duration() ) ;
        VideoPlayer[] made = { null } ;
        player = made[0] = new VideoPlayer( file, i, WIDTH, new VideoPlayer.Listener() {
            private final AtomicReference<Runnable> next = new AtomicReference<>() ;

            @Override
            public void frame( BufferedImage image, double t ) {
                // Only the latest is drawn if the screen can't keep up
                if( next.getAndSet( () -> show( image, t ) ) == null ) SwingUtilities.invokeLater( () -> {
                    Runnable r = next.getAndSet( null ) ;
                    if( player == made[0] ) r.run() ;
                } ) ;
            }

            @Override
            public void ended( String problem ) {
                SwingUtilities.invokeLater( () -> {
                    if( player != made[0] ) return ;
                    ended = true ;
                    setPlaying( false ) ;
                    if( problem != null ) view().setMessage( problem ) ;
                } ) ;
            }
        } ) ;
        player.setVolume( prefs.getDouble( PREF_VOLUME, 1 ) ) ;
        player.setSpeed( speed() ) ;
        setPlaying( true ) ;
        seek( start ) ;
    }

    private void show( BufferedImage image, double t ) {
        time = t ;
        view().setImage( image ) ;
        if( fresh ) view().revalidate() ;            // now its shape is known
        fresh = false ;
        bar.setTime( t ) ;
        moved() ;
        if( !stopping || !playing ) return ;
        double next = after( model.getListedTimes(), playedFrom ) ;
        if( t < next - 0.02 ) return ;
        setPlaying( false ) ;
        player.setPaused( true ) ;
    }

    void close() {
        look.cancel() ;
        jump.stop() ;
        if( player != null ) player.stop() ;
        player = null ;
        if( !on ) return ;
        on = false ;
        ledTo = -1 ;
        onTime.accept( Double.NaN ) ;
        arrange() ;
        screen.setImage( null ) ;
        small.setImage( null ) ;
    }

    /** Shows the video there from now on, opening it if it isn't on. */
    void moveTo( VideoPlace p ) {
        BufferedImage i = on ? view().getImage() : null ;
        ZoomView.Look l = view().getLook() ;
        stopChoosing() ;
        place = p ;
        prefs.put( PREF_PLACE, p.name() ) ;
        Prefs.flush( prefs ) ;
        if( !on ) {
            play() ;
            return ;
        }
        if( i != null ) view().setImage( i ) ;       // at once, also when paused
        view().setLook( l ) ;                        // and still zoomed in as it was
        if( p == VideoPlace.DISPLAY ) model.pause() ;
        arrange() ;
    }

    private void arrange() {
        bar.setBesideStages( place != VideoPlace.DISPLAY ) ;
        screen.setMoving( on && place != VideoPlace.SMALL ) ;
        small.setMoving( isIn( VideoPlace.SMALL ) ) ;
        screen.setVisible( on && place != VideoPlace.SMALL ) ;
        small.setVisible( isIn( VideoPlace.SMALL ) ) ;
        if( isIn( VideoPlace.WINDOW ) ) openWindow() ;
        else if( window != null ) {
            window.dispose() ;
            window = null ;
        }
        onArranged.run() ;
    }

    // ---------------- Its own window ----------------

    private void openWindow() {
        if( window != null ) return ;
        window = new JFrame( model.getOpen().title() + " — Video" ) ;
        JPanel p = new JPanel( new BorderLayout() ) ;
        JPanel easel = new JPanel( new BorderLayout() ) {
            @Override
            protected void paintComponent( java.awt.Graphics g ) {
                g.setColor( UiKeys.color( UiKeys.EASEL ) ) ;
                g.fillRect( 0, 0, getWidth(), getHeight() ) ;
            }
        } ;
        easel.add( screen ) ;
        p.add( easel, BorderLayout.CENTER ) ;
        p.add( bar, BorderLayout.SOUTH ) ;
        Pinch.listen( p, factor -> {
            Point at = screen.getMousePosition() ;
            if( at != null ) screen.zoomBy( factor, at ) ;
        } ) ;
        for( int k : new int[]{ KeyEvent.VK_SPACE, KeyEvent.VK_LEFT, KeyEvent.VK_RIGHT, KeyEvent.VK_HOME, KeyEvent.VK_ESCAPE, KeyEvent.VK_V, KeyEvent.VK_N, KeyEvent.VK_UP, KeyEvent.VK_DOWN,
                                KeyEvent.VK_EQUALS, KeyEvent.VK_PLUS, KeyEvent.VK_MINUS, KeyEvent.VK_0 } ) {
            p.getInputMap( JComponent.WHEN_IN_FOCUSED_WINDOW ).put( KeyStroke.getKeyStroke( k, 0 ), k ) ;
            p.getActionMap().put( k, new AbstractAction() {
                @Override
                public void actionPerformed( ActionEvent e ) {
                    windowKey( k ) ;
                }
            } ) ;
        }
        window.setContentPane( p ) ;
        window.setMinimumSize( new Dimension( 700, 400 ) ) ;
        window.setBounds( windowBounds() ) ;
        window.setDefaultCloseOperation( JFrame.DO_NOTHING_ON_CLOSE ) ;
        window.addWindowListener( new WindowAdapter() {
            @Override
            public void windowClosing( WindowEvent e ) {
                close() ;
            }
        } ) ;
        JFrame w = window ;
        window.addComponentListener( new ComponentAdapter() {
            @Override public void componentMoved( ComponentEvent e )   { saveBounds( w ) ; }
            @Override public void componentResized( ComponentEvent e ) { saveBounds( w ) ; }
        } ) ;
        window.setVisible( true ) ;
    }

    private void windowKey( int k ) {
        switch( k ) {
            case KeyEvent.VK_ESCAPE                 -> { if( !stopChoosing() ) close() ; }
            case KeyEvent.VK_V                      -> close() ;
            case KeyEvent.VK_EQUALS, KeyEvent.VK_PLUS -> screen.zoom( 1 ) ;
            case KeyEvent.VK_MINUS                  -> screen.zoom( -1 ) ;
            case KeyEvent.VK_0                      -> screen.setLook( ZoomView.Look.WHOLE ) ;
            default                                 -> key( k ) ;
        }
    }

    private void saveBounds( JFrame w ) {
        if( w != window || !w.isShowing() ) return ;
        Rectangle r = w.getBounds() ;
        prefs.put( PREF_BOUNDS, r.x + "," + r.y + "," + r.width + "," + r.height ) ;
    }

    /** Where it last was, if that is still on a screen; else in the middle of a screen the app isn't on, if there is one. */
    private Rectangle windowBounds() {
        GraphicsConfiguration mine = SwingUtilities.getWindowAncestor( small ) == null ? null : SwingUtilities.getWindowAncestor( small ).getGraphicsConfiguration() ;
        Rectangle other = null, here = mine == null ? new Rectangle( 0, 0, 1280, 800 ) : mine.getBounds() ;
        Rectangle last = parse( prefs.get( PREF_BOUNDS, "" ) ) ;
        for( GraphicsDevice d : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices() ) {
            Rectangle s = d.getDefaultConfiguration().getBounds() ;
            if( last != null ) {
                Rectangle seen = s.intersection( last ) ;
                if( seen.width > 150 && seen.height > 100 ) return last ;
            }
            if( mine != null && d != mine.getDevice() ) other = s ;
        }
        Rectangle s = other != null ? other : here ;
        int w = s.width * 7 / 10, h = Math.min( s.height * 8 / 10, w * 9 / 16 + 110 ) ;
        return new Rectangle( s.x + ( s.width - w ) / 2, s.y + ( s.height - h ) / 2, w, h ) ;
    }

    static Rectangle parse( String s ) {
        try {
            String[] p = s.split( "," ) ;
            Rectangle r = new Rectangle( Integer.parseInt( p[0] ), Integer.parseInt( p[1] ), Integer.parseInt( p[2] ), Integer.parseInt( p[3] ) ) ;
            return r.width > 0 && r.height > 0 ? r : null ;
        }
        catch( RuntimeException e ) {
            return null ;
        }
    }

    private PictureInPicture.Place savedPlace() {
        return PictureInPicture.Place.parse( prefs.get( PREF_SMALL, "" ), new PictureInPicture.Place( 0, 1, 0.42 ) ) ;     // the other corner from the first picture's
    }

    private void savePlace() {
        prefs.put( PREF_SMALL, small.getPlace().toText() ) ;
        Prefs.flush( prefs ) ;
    }

    // ---------------- Playing ----------------

    private void setPlaying( boolean p ) {
        playing = p ;
        bar.setPlaying( p ) ;
    }

    private void togglePlay() {
        if( player == null ) return ;
        setPlaying( !playing ) ;
        playedFrom = time ;
        if( ended )               seek( start ) ;
        else if( stale && playing ) seek( time ) ;
        else        player.setPaused( !playing ) ;
    }

    private void seek( double t ) {
        if( player == null ) return ;
        time  = Math.max( 0, Math.min( player.duration() - 0.5, t ) ) ;
        ended = false ;
        stale = false ;
        playedFrom = time ;
        player.play( time, !playing ) ;
        bar.setTime( time ) ;
        moved() ;
    }

    private double speed() {
        double s = prefs.getDouble( PREF_SPEED, 1 ) ;
        return SPEEDS.contains( s ) ? s : 1 ;
    }

    private void changeSpeed( int steps ) {
        double was = speed(), s = SPEEDS.get( Math.max( 0, Math.min( SPEEDS.size() - 1, SPEEDS.indexOf( was ) + steps ) ) ) ;
        if( s == was ) return ;
        prefs.putDouble( PREF_SPEED, s ) ;
        bar.setSpeed( s ) ;
        if( player == null ) return ;
        player.setSpeed( s ) ;
        if( playing ) seek( time ) ;              // otherwise from when it plays on
        else          stale = true ;
    }

    /** The video is at another moment. */
    private void moved() {
        onTime.accept( time ) ;
        if( cutLike() != cut ) followZone() ;
        if( leading ) lead() ;
    }

    /** Shows the last listed stage the video has reached, when that is another one than before. */
    private void lead() {
        int i = reached( model.getListedTimes(), time ), stage = i < 0 ? -1 : model.getListed().get( i ) ;
        if( stage == ledTo ) return ;             // also if the user has chosen another since: the video is about to go there
        ledTo = stage ;
        if( stage < 0 || stage == model.getStage() && model.getShown() == Shown.STAGE ) return ;
        moving = true ;
        try {
            model.pause() ;
            model.showStage( stage ) ;
        }
        finally {
            moving = false ;
        }
    }

    private void nextFrame() {
        double t = after( model.getListedTimes(), time ) ;
        if( t < Double.MAX_VALUE ) seek( t ) ;
    }

    /** The place in a list of times, in order, of the last at or before this one; -1 for none. */
    static int reached( List<Double> times, double t ) {
        int n = 0 ;
        while( n < times.size() && times.get( n ) <= t + 0.05 ) n++ ;      // a picture's time isn't exactly the frame's
        return n - 1 ;
    }

    /** The first of the times after this one, not counting one it is at; MAX_VALUE for none. */
    static double after( List<Double> times, double t ) {
        return times.stream().filter( x -> x > t + 0.1 ).findFirst().orElse( Double.MAX_VALUE ) ;
    }

    /** A stage was chosen while the video is on: the video goes to its moment, unless the stages are playing or it isn't to follow. */
    private void stageChosen() {
        if( moving ) return ;
        boolean here = place == VideoPlace.DISPLAY ;
        if( !here && ( model.isPlaying() || !prefs.getBoolean( PREF_FOLLOW, true ) ) ) return ;
        start = model.getStages().get( model.getStage() ).time() ;
        bar.setPaintingOnlyPossible( stageQuad() != null ) ;
        followZone() ;                            // the paper may have moved
        jump.restart() ;                          // if the video is still opening, it starts there
    }

    /** A key without modifiers. @return true if it means something to the video */
    boolean key( int code ) {
        switch( code ) {
            case KeyEvent.VK_SPACE -> togglePlay() ;
            case KeyEvent.VK_LEFT  -> seek( time - VideoBar.SKIP ) ;
            case KeyEvent.VK_RIGHT -> seek( time + VideoBar.SKIP ) ;
            case KeyEvent.VK_HOME  -> seek( start ) ;
            case KeyEvent.VK_N     -> nextFrame() ;
            case KeyEvent.VK_UP    -> changeSpeed( 1 ) ;
            case KeyEvent.VK_DOWN  -> changeSpeed( -1 ) ;
            case KeyEvent.VK_END, KeyEvent.VK_Z, KeyEvent.VK_DELETE, KeyEvent.VK_BACK_SPACE -> { }       // for the stages only
            default -> { return false ; }
        }
        return true ;
    }

    private VideoBar.Control controls() {
        return new VideoBar.Control() {
            @Override public void togglePlay()        { VideoDeck.this.togglePlay() ; }
            @Override public void seek( double t )    { VideoDeck.this.seek( t ) ; }
            @Override public void skip( double by )   { VideoDeck.this.seek( time + by ) ; }
            @Override public void restart()           { VideoDeck.this.seek( start ) ; }
            @Override public void changeSpeed( int steps ) { VideoDeck.this.changeSpeed( steps ) ; }
            @Override public void nextFrame()         { VideoDeck.this.nextFrame() ; }
            @Override public void setFollowing( boolean b ) { prefs.putBoolean( PREF_FOLLOW, b ) ; }

            @Override
            public void setVolume( double v ) {
                prefs.putDouble( PREF_VOLUME, v ) ;
                if( player != null ) player.setVolume( v ) ;
            }

            @Override
            public void setStopping( boolean b ) {
                stopping   = b ;
                playedFrom = time ;
                prefs.putBoolean( PREF_STOP, b ) ;
            }

            @Override
            public void setLeading( boolean b ) {
                leading = b ;
                ledTo   = -1 ;
                prefs.putBoolean( PREF_LEAD, b ) ;
                if( b && player != null ) lead() ;
            }

            @Override
            public void setPaintingOnly( boolean b ) {
                prefs.putBoolean( PREF_PAINTING_ONLY, b ) ;
                followZone() ;
            }
        } ;
    }

    // ---------------- Which part is seen ----------------

    /** The stage the video is cut like: the last it has reached, as the paper may move in the course of it. */
    private int cutLike() {
        if( !on || size == null ) return model.getStage() ;
        return Math.max( 0, reached( model.getStages().stream().map( Picture::time ).toList(), time ) ) ;
    }

    private Quad stageQuad() {
        return model.getOpen() == null ? null : model.getStages().get( cutLike() ).quad() ;
    }

    /** With "painting only", shows the part the last stage it reached was cut from, and in it the focus zone; otherwise all of it. */
    void followZone() {
        cut = cutLike() ;
        Quad q = stageQuad() ;
        boolean part = prefs.getBoolean( PREF_PAINTING_ONLY, true ) && q != null && size != null ;
        Zone z = part ? within( q, size, zone.get() ) : Zone.ALL ;
        screen.setZone( z ) ;
        small.setZone( z ) ;
    }

    /** The part of a video frame that a zone of the picture cut from it covers. */
    static Zone within( Quad q, Video.Info frame, Zone zone ) {
        double x0 = 1e9, y0 = 1e9, x1 = -1e9, y1 = -1e9 ;
        for( Pt c : q.corners() ) {
            x0 = Math.min( x0, c.x() ) ; x1 = Math.max( x1, c.x() ) ;
            y0 = Math.min( y0, c.y() ) ; y1 = Math.max( y1, c.y() ) ;
        }
        double w = x1 - x0, h = y1 - y0 ;
        double l = Math.max( 0, ( x0 + zone.x() * w ) / frame.width() ),  r = Math.min( 1, ( x0 + ( zone.x() + zone.width() ) * w ) / frame.width() ) ;
        double t = Math.max( 0, ( y0 + zone.y() * h ) / frame.height() ), b = Math.min( 1, ( y0 + ( zone.y() + zone.height() ) * h ) / frame.height() ) ;
        return r - l > 0.01 && b - t > 0.01 ? new Zone( l, t, r - l, b - t ) : Zone.ALL ;
    }
}
