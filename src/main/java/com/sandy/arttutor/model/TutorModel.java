package com.sandy.arttutor.model;

import com.sandy.arttutor.core.Tutorial ;
import com.sandy.arttutor.core.Tutorial.Picture ;
import com.sandy.arttutor.io.BookmarkFile ;
import com.sandy.arttutor.io.GroupsFile ;
import com.sandy.arttutor.io.PaintingsFile ;
import com.sandy.arttutor.io.Workspace ;
import com.sandy.arttutor.io.Workspace.Entry ;
import com.sandy.arttutor.io.Workspace.State ;
import com.sandy.arttutor.model.event.TutorEvent ;
import com.sandy.arttutor.model.event.TutorListener ;

import java.io.File ;
import java.io.IOException ;
import java.util.ArrayList ;
import java.util.Collections ;
import java.util.Comparator ;
import java.util.HashMap ;
import java.util.LinkedHashMap ;
import java.util.LinkedHashSet ;
import java.util.List ;
import java.util.Map ;
import java.util.Optional ;
import java.util.Set ;
import java.util.concurrent.CopyOnWriteArrayList ;
import java.util.stream.IntStream ;

/**
 * The workspace, the open tutorial, which of its pictures is on display and
 * how it is being played.
 */
public final class TutorModel {

    /** Seconds per picture, slowest first. */
    public static final List<Double> SPEEDS = List.of( 5.0, 3.0, 2.0, 1.5, 1.0, 0.75, 0.5, 0.25 ) ;
    private static final int DEFAULT_SPEED = 3 ;

    private final List<TutorListener> listeners = new CopyOnWriteArrayList<>() ;

    private Workspace   workspace ;
    private List<Entry> tutorials = List.of() ;
    private Entry       open ;
    private Shown       shown = Shown.STAGE ;
    private int         stage ;
    private final Map<Integer, Pin> pins = new LinkedHashMap<>() ;     // the small windows, oldest first
    private int         nextPin ;
    private Set<String> bookmarks = new LinkedHashSet<>() ;            // by image
    private Listing     listing = Listing.ALL ;
    private String      sketch ;                                       // the sketch's image; null for none
    private final Set<String> added = new LinkedHashSet<>(), hidden = new LinkedHashSet<>() ;    // by image, and by Painting.key()
    private List<String> order = List.of() ;                           // Painting.key()s as the user arranged them; empty for the usual order
    private int         cameFrom = -1 ;                                // the stage to go back to from a painting that is a stage too; -1 for none
    private final Set<String> groups = new LinkedHashSet<>() ;         // their names
    private final Map<String, String> groupOf = new HashMap<>() ;      // by image
    private final Set<String> collapsed = new LinkedHashSet<>() ;      // groups, and empty for the stages in none
    private String      shownGroup ;                                   // empty for the stages in no group, null for all
    private boolean     pinShowing ;
    private boolean     playing ;
    private int         speed = DEFAULT_SPEED ;

    public void addListener( TutorListener l ) {
        listeners.add( l ) ;
    }

    // ---------------- Workspace ----------------

    public Workspace getWorkspace() {
        return workspace ;
    }

    public List<Entry> getTutorials() {
        return tutorials ;
    }

    /** Opens a workspace and lists its tutorials; the open tutorial stays open. */
    public void setWorkspace( Workspace w ) {
        workspace = w ;
        refresh() ;
    }

    /** Looks at the workspace's folders again. */
    public void refresh() {
        tutorials = workspace == null ? List.of() : List.copyOf( workspace.list() ) ;
        fire( new TutorEvent.WorkspaceChanged( tutorials ) ) ;
    }

    /** The listed tutorial in this folder, if any. */
    public Optional<Entry> find( File folder ) {
        return tutorials.stream().filter( e -> e.folder().equals( folder ) ).findFirst() ;
    }

    // ---------------- The open tutorial ----------------

    /** @param e a READY entry, from the workspace or not; or null for none */
    public void open( Entry e ) {
        open( e, 0, List.of() ) ;
    }

    /**
     * Opens a tutorial as the user left it.
     *
     * @param atStage the nearest there is
     * @param pinned  the pictures for the small windows; those the tutorial doesn't have are left out
     */
    public void open( Entry e, int atStage, List<Pin> pinned ) {
        if( e != null && e.state() != State.READY ) throw new IllegalArgumentException( e.title() + " can't be opened" ) ;
        open    = e ;
        stage   = Math.max( 0, Math.min( lastStage(), atStage ) ) ;
        shown   = Shown.STAGE ;
        pins.clear() ;
        for( Pin p : pinned ) if( has( p ) ) pins.put( nextPin++, p ) ;
        if( pinShowing ) needPin() ;
        readBookmarks() ;
        readPaintings() ;
        readGroups() ;
        cameFrom = -1 ;
        setPlaying( false ) ;
        fire( new TutorEvent.TutorialOpened( e ) ) ;
        firePicture() ;
        firePins() ;
    }

    public Entry getOpen() {
        return open ;
    }

    public List<Picture> getStages() {
        return open == null ? List.of() : open.tutorial().stages() ;
    }

    public int getStage() {
        return stage ;
    }

    public Shown getShown() {
        return shown ;
    }

    /** The picture for a choice; empty if the tutorial doesn't have it. */
    public Optional<Picture> picture( Shown s ) {
        if( open == null ) return Optional.empty() ;
        Tutorial t = open.tutorial() ;
        return switch( s ) {
            case STAGE     -> Optional.of( t.stages().get( stage ) ) ;
            case REFERENCE -> Optional.ofNullable( t.reference() ) ;
            case FINAL     -> Optional.ofNullable( t.finished() ) ;
        } ;
    }

    /** The tutorial's video; empty if it wasn't kept. */
    public Optional<File> videoFile() {
        if( open == null || open.tutorial().source() == null || open.tutorial().source().video() == null ) return Optional.empty() ;
        return Optional.of( new File( open.folder(), open.tutorial().source().video() ) ).filter( File::isFile ) ;
    }

    /** Stops playing the stages. */
    public void pause() {
        setPlaying( false ) ;
    }

    /** The image file on display; empty with no tutorial open. */
    public Optional<File> displayedFile() {
        return picture( shown ).map( p -> open.file( p ) ) ;
    }

    // ---------------- Moving about ----------------

    /** Shows a stage (the nearest there is). Playing stops at the last one. */
    public void showStage( int i ) {
        if( open == null ) return ;
        cameFrom = -1 ;
        stage = Math.max( 0, Math.min( lastStage(), i ) ) ;
        shown = Shown.STAGE ;
        if( step( stage, 1 ) < 0 ) setPlaying( false ) ;
        firePicture() ;
    }

    /**
     * Shows the original or the final painting, pausing play. Asking for the
     * one already showing goes back to the stage, so that a second click
     * flips between the two.
     */
    public void show( Shown s ) {
        if( s == Shown.STAGE || s == shown ) {
            showStage( stage ) ;
            return ;
        }
        if( picture( s ).isEmpty() ) return ;
        setPlaying( false ) ;
        shown = s ;
        firePicture() ;
    }

    /** From the original or final painting, Next and Previous go back to the current stage. */
    public void next()     { move( 1 ) ; }
    public void previous() { move( -1 ) ; }
    public void first()    { toEnd( -1 ) ; }
    public void last()     { toEnd( 1 ) ; }

    public boolean canGoBack()    { return open != null && ( shown != Shown.STAGE || step( stage, -1 ) >= 0 ) ; }
    public boolean canGoForward() { return open != null && ( shown != Shown.STAGE || step( stage, 1 ) >= 0 ) ; }

    /** The stages listed, by their time in the video. */
    public List<Integer> getListed() {
        Listing l = getListing() ;
        String g = getShownGroup() ;
        return IntStream.range( 0, getStages().size() ).filter( i -> isIn( i, g ) )
                .filter( i -> l == Listing.ALL || isBookmarked( i ) == ( l == Listing.ONLY_BOOKMARKS ) ).boxed().toList() ;
    }

    /** The listed stages' times in the video. */
    public List<Double> getListedTimes() {
        return getListed().stream().map( i -> getStages().get( i ).time() ).toList() ;
    }

    /** The stages to go through, as they are seen: group by group when all groups are listed. */
    public List<Integer> getOrder() {
        if( !isInSections() ) return getListed() ;
        List<Integer> l = new ArrayList<>() ;
        getSections().forEach( g -> l.addAll( stagesIn( g ) ) ) ;
        return l ;
    }

    private void move( int by ) {
        int i = shown == Shown.STAGE ? step( stage, by ) : stage ;
        if( i >= 0 ) showStage( i ) ;
        else         setPlaying( false ) ;
    }

    private void toEnd( int way ) {
        List<Integer> l = getOrder() ;
        if( !l.isEmpty() ) showStage( l.get( way < 0 ? 0 : l.size() - 1 ) ) ;
    }

    /** The listed stage before or after this one, or the nearest in time if this isn't listed itself; -1 for none. */
    private int step( int from, int by ) {
        List<Integer> order = getOrder() ;
        int at = order.indexOf( from ) ;
        if( at >= 0 ) return at + by >= 0 && at + by < order.size() ? order.get( at + by ) : -1 ;
        int best = -1 ;
        for( int i : getListed() ) {
            if( by > 0 && i > from )  return i ;
            if( by < 0 && i < from )  best = i ;
        }
        return best ;
    }

    /**
     * Some stages were taken out of the open tutorial. Everything else stays
     * as it is: the stage on display, if it is still there, and the small windows.
     */
    public void stagesRemoved( Tutorial now ) {
        List<Picture> old = getStages() ;
        List<String> left = now.stages().stream().map( Picture::image ).toList() ;
        setPlaying( false ) ;
        int at = left.indexOf( old.get( stage ).image() ) ;
        if( at < 0 ) at = (int) old.subList( 0, stage ).stream().filter( p -> left.contains( p.image() ) ).count() ;     // the one after it
        stage = Math.min( left.size() - 1, at ) ;
        for( Integer id : List.copyOf( pins.keySet() ) ) {
            Pin p = pins.get( id ) ;
            if( p.what() != Shown.STAGE ) continue ;
            int i = left.indexOf( old.get( p.stage() ).image() ) ;
            if( i < 0 ) pins.remove( id ) ;
            else        pins.put( id, new Pin( Shown.STAGE, i ) ) ;
        }
        if( pins.isEmpty() ) pinShowing = false ;
        for( Picture p : old ) if( !left.contains( p.image() ) ) {
            bookmarks.remove( p.image() ) ;
            groupOf.remove( p.image() ) ;
        }
        for( Picture p : old ) if( !left.contains( p.image() ) ) {
            forgetPainting( p.image() ) ;
            leaveOrder( p.image() ) ;
        }
        cameFrom = -1 ;
        open = new Entry( open.folder(), open.state(), open.title(), now, null ) ;
        if( getBookmarks().isEmpty() ) listing = Listing.ALL ;
        fire( new TutorEvent.BookmarksChanged( true ) ) ;
        firePaintings() ;
        fireGroups() ;
        firePicture() ;
        firePins() ;
    }

    // ---------------- Bookmarks ----------------

    /** The bookmarked stages, in order. */
    public List<Integer> getBookmarks() {
        return IntStream.range( 0, getStages().size() ).filter( this::isBookmarked ).boxed().toList() ;
    }

    /** The bookmarked images, as they are saved. */
    public Set<String> getBookmarkedImages() {
        return Set.copyOf( bookmarks ) ;
    }

    public boolean isBookmarked( int stage ) {
        return stage < getStages().size() && bookmarks.contains( getStages().get( stage ).image() ) ;
    }

    public void toggleBookmark( int stage ) {
        if( stage < 0 || stage >= getStages().size() ) return ;
        String image = getStages().get( stage ).image() ;
        if( !bookmarks.remove( image ) ) bookmarks.add( image ) ;
        if( getBookmarks().isEmpty() ) listing = Listing.ALL ;
        fire( new TutorEvent.BookmarksChanged( true ) ) ;
    }

    /** Bookmarks all of these. @param onlyThese true to remove every other bookmark */
    public void bookmark( List<Integer> stages, boolean onlyThese ) {
        if( onlyThese ) bookmarks.clear() ;
        for( int i : stages ) bookmarks.add( getStages().get( i ).image() ) ;
        if( getBookmarks().isEmpty() ) listing = Listing.ALL ;
        fire( new TutorEvent.BookmarksChanged( true ) ) ;
    }

    /** The bookmarked stages in the group that is listed, or all if every stage is. */
    public List<Integer> getBookmarksInGroup() {
        String g = getShownGroup() ;
        return getBookmarks().stream().filter( i -> isIn( i, g ) ).toList() ;
    }

    /** Which stages of the group are listed now: all of them if there would be none otherwise. */
    public Listing getListing() {
        int marked = getBookmarksInGroup().size() ;
        String g = getShownGroup() ;
        return marked == 0 || listing == Listing.WITHOUT_BOOKMARKS && marked == ( g == null ? getStages().size() : groupSize( g ) ) ? Listing.ALL : listing ;
    }

    public void setListing( Listing l ) {
        if( l == listing ) return ;
        listing = l ;
        fire( new TutorEvent.BookmarksChanged( false ) ) ;
    }

    private void readBookmarks() {
        try {
            bookmarks = open == null ? new LinkedHashSet<>() : BookmarkFile.read( open.folder() ) ;
        }
        catch( IOException e ) {
            bookmarks = new LinkedHashSet<>() ;        // the file is put aside if new ones are saved
        }
        if( getBookmarks().isEmpty() ) listing = Listing.ALL ;
    }

    // ---------------- Groups ----------------

    /** The groups' names, in the order of their first stages; those without stages last. */
    public List<String> getGroups() {
        Map<String, Integer> first = new HashMap<>() ;
        for( int i = 0; i < getStages().size(); i++ ) if( groupOf( i ) != null ) first.putIfAbsent( groupOf( i ), i ) ;
        return groups.stream().sorted( Comparator.comparingInt( g -> first.getOrDefault( g, Integer.MAX_VALUE ) ) ).toList() ;
    }

    /** @return null if the stage is in no group */
    public String groupOf( int stage ) {
        return stage < 0 || stage >= getStages().size() ? null : groupOf.get( getStages().get( stage ).image() ) ;
    }

    /** @param group empty for the stages in no group */
    public int groupSize( String group ) {
        return (int) IntStream.range( 0, getStages().size() ).filter( i -> isIn( i, group ) ).count() ;
    }

    /** @param group empty for no group, null for any */
    private boolean isIn( int stage, String group ) {
        if( group == null ) return true ;
        String g = groupOf( stage ) ;
        return group.isEmpty() ? g == null : group.equals( g ) ;
    }

    /** Whether all stages are listed under their groups' names. */
    public boolean isInSections() {
        return shownGroup == null && !groups.isEmpty() ;
    }

    /** The groups in order, with an empty name among them for the stages in none, if there are any listed. */
    public List<String> getSections() {
        List<String> l = new ArrayList<>( getGroups() ) ;
        List<Integer> loose = stagesIn( "" ) ;
        if( loose.isEmpty() ) return l ;
        int at = 0 ;
        while( at < l.size() && firstOf( l.get( at ) ) < firstOf( "" ) ) at++ ;
        l.add( at, "" ) ;
        return l ;
    }

    private int firstOf( String group ) {
        return IntStream.range( 0, getStages().size() ).filter( i -> isIn( i, group ) ).findFirst().orElse( Integer.MAX_VALUE ) ;
    }

    /** The listed stages in a group. @param group empty for no group */
    public List<Integer> stagesIn( String group ) {
        return getListed().stream().filter( i -> isIn( i, group ) ).toList() ;
    }

    public boolean isCollapsed( String group ) {
        return collapsed.contains( group ) ;
    }

    /** Hides a group's stages under its name, or shows them. They are still gone through. */
    public void setCollapsed( String group, boolean b ) {
        if( b ? collapsed.add( group ) : collapsed.remove( group ) ) fireGroups() ;
    }

    public void setAllCollapsed( boolean b ) {
        collapsed.clear() ;
        if( b ) collapsed.addAll( getSections() ) ;
        fireGroups() ;
    }

    /** The only group listed; empty for the stages in no group, null for all stages. */
    public String getShownGroup() {
        return shownGroup ;
    }

    /** Lists one group, and goes to its first stage unless one of it is on display. @param group as for getShownGroup */
    public void showGroup( String group ) {
        if( group != null && groupSize( group ) == 0 ) return ;
        shownGroup = group ;
        fireGroups() ;
        List<Integer> l = getListed() ;
        if( shown != Shown.STAGE || l.isEmpty() || l.contains( stage ) ) return ;
        setPlaying( false ) ;
        showStage( l.get( 0 ) ) ;
    }

    /** Puts stages in a group, out of any other. @param group made if there is none of that name; null for no group */
    public void moveToGroup( List<Integer> stages, String group ) {
        String g = group == null ? null : named( group ).orElse( group.strip() ) ;
        if( g != null && g.isEmpty() ) return ;
        if( g != null ) groups.add( g ) ;
        for( int i : stages ) {
            String image = getStages().get( i ).image() ;
            if( g == null ) groupOf.remove( image ) ;
            else            groupOf.put( image, g ) ;
        }
        fireGroups() ;
    }

    /** @return false if another group has that name, or it is no name */
    public boolean renameGroup( String from, String to ) {
        String name = to.strip() ;
        if( !groups.contains( from ) || name.isEmpty() || named( name ).filter( g -> !g.equals( from ) ).isPresent() ) return false ;
        groups.remove( from ) ;
        groups.add( name ) ;
        groupOf.replaceAll( ( image, g ) -> g.equals( from ) ? name : g ) ;
        if( from.equals( shownGroup ) ) shownGroup = name ;
        if( collapsed.remove( from ) ) collapsed.add( name ) ;
        fireGroups() ;
        return true ;
    }

    /** Its stages stay, in no group. */
    public void deleteGroup( String group ) {
        if( !groups.remove( group ) ) return ;
        groupOf.values().removeIf( group::equals ) ;
        collapsed.remove( group ) ;
        fireGroups() ;
    }

    private Optional<String> named( String name ) {
        return groups.stream().filter( g -> g.equalsIgnoreCase( name.strip() ) ).findFirst() ;
    }

    /** As they are saved. */
    public GroupsFile.Groups getGroupsToSave() {
        return new GroupsFile.Groups( shownGroup, collapsed.stream().sorted().toList(), getGroups().stream().map( g -> new GroupsFile.Group( g,
                getStages().stream().map( Picture::image ).filter( i -> g.equals( groupOf.get( i ) ) ).toList() ) ).toList() ) ;
    }

    private void readGroups() {
        groups.clear() ;
        groupOf.clear() ;
        collapsed.clear() ;
        shownGroup = null ;
        if( open == null ) return ;
        try {
            GroupsFile.Groups r = GroupsFile.read( open.folder() ) ;
            for( GroupsFile.Group g : r.groups() ) {
                groups.add( g.name() ) ;
                for( String i : g.stages() ) groupOf.put( i, g.name() ) ;
            }
            r.collapsed().stream().filter( g -> g.isEmpty() || groups.contains( g ) ).forEach( collapsed::add ) ;
            shownGroup = r.shown() ;
            checkShownGroup() ;
        }
        catch( IOException e ) {
            // the file is put aside if something is changed
        }
    }

    /** Lists all stages again if the group has none left. */
    private void checkShownGroup() {
        if( shownGroup != null && ( groups.isEmpty() || groupSize( shownGroup ) == 0 ) ) shownGroup = null ;
    }

    private void fireGroups() {
        checkShownGroup() ;
        fire( new TutorEvent.GroupsChanged() ) ;
    }

    // ---------------- Paintings ----------------

    /** The pictures for the Paintings panel: the original, the sketch, the final painting, then the stages added; or as the user arranged them. */
    public List<Painting> getPaintings() {
        if( open == null ) return List.of() ;
        List<Painting> l = new ArrayList<>() ;
        picture( Shown.REFERENCE ).ifPresent( p -> l.add( new Painting( Painting.Kind.ORIGINAL, p, -1 ) ) ) ;
        int s = getSketch() ;
        if( s >= 0 ) l.add( new Painting( Painting.Kind.SKETCH, getStages().get( s ), s ) ) ;
        picture( Shown.FINAL ).ifPresent( p -> l.add( new Painting( Painting.Kind.FINAL, p, -1 ) ) ) ;
        for( int i = 0; i < getStages().size(); i++ ) {
            Picture p = getStages().get( i ) ;
            if( i != s && added.contains( p.image() ) ) l.add( new Painting( Painting.Kind.ADDED, p, i ) ) ;
        }
        l.sort( Comparator.comparingInt( p -> order.contains( p.key() ) ? order.indexOf( p.key() ) : Integer.MAX_VALUE ) ) ;
        return l ;
    }

    /** The painting that is this stage; empty if the stage isn't in the panel. */
    public Optional<Painting> paintingOf( int stage ) {
        return getPaintings().stream().filter( p -> p.stage() == stage ).findFirst() ;
    }

    /** As it is saved. */
    public PaintingsFile.Choice getPaintingsChoice() {
        return new PaintingsFile.Choice( sketch, added, hidden, order ) ;
    }

    public boolean isPaintingVisible( Painting p ) {
        return !hidden.contains( p.key() ) ;
    }

    public void setPaintingVisible( Painting p, boolean b ) {
        if( b ? hidden.remove( p.key() ) : hidden.add( p.key() ) ) firePaintings() ;
    }

    /** Puts a stage in the Paintings panel. */
    public void addPainting( int stage ) {
        if( stage < 0 || stage >= getStages().size() || paintingOf( stage ).isPresent() ) return ;
        added.add( getStages().get( stage ).image() ) ;
        firePaintings() ;
    }

    /** Takes a stage out of the Paintings panel; it stays a stage. */
    public void removePainting( int stage ) {
        if( stage < 0 || stage >= getStages().size() || paintingOf( stage ).isEmpty() ) return ;
        forgetPainting( getStages().get( stage ).image() ) ;
        leaveOrder( getStages().get( stage ).image() ) ;      // added again, it comes last
        firePaintings() ;
    }

    /** Moves a painting to just before or after another. */
    public void movePainting( Painting p, Painting to, boolean after ) {
        List<String> was = getPaintings().stream().map( Painting::key ).toList(), l = new ArrayList<>( was ) ;
        if( p.key().equals( to.key() ) || !l.contains( to.key() ) || !l.remove( p.key() ) ) return ;
        l.add( l.indexOf( to.key() ) + ( after ? 1 : 0 ), p.key() ) ;
        if( l.equals( was ) ) return ;
        order = List.copyOf( l ) ;
        firePaintings() ;
    }

    public boolean isPaintingsArranged() {
        return !order.isEmpty() ;
    }

    /** Puts the paintings back in the usual order. */
    public void resetPaintingsOrder() {
        if( order.isEmpty() ) return ;
        order = List.of() ;
        firePaintings() ;
    }

    /** The stage that is the sketch; -1 for none. */
    public int getSketch() {
        for( int i = 0; i < getStages().size(); i++ ) if( getStages().get( i ).image().equals( sketch ) ) return i ;
        return -1 ;
    }

    /** @param stage the stage that is the sketch; -1 for none */
    public void setSketch( int stage ) {
        if( stage == getSketch() || stage >= getStages().size() ) return ;
        if( sketch != null ) forgetPainting( sketch ) ;
        if( stage >= 0 ) {
            String image = getStages().get( stage ).image() ;
            forgetPainting( image ) ;
            sketch = image ;
        }
        firePaintings() ;
    }

    /** Shows a painting in the display; asking for the one already showing goes back to the stage before. */
    public void show( Painting p ) {
        if( p.stage() < 0 ) {
            show( p.pin().what() ) ;
            return ;
        }
        int before = stage, back = cameFrom ;
        boolean again = isOnDisplay( p ) ;
        setPlaying( false ) ;
        if( again ) {
            if( back >= 0 ) showStage( back ) ;
            return ;
        }
        showStage( p.stage() ) ;
        cameFrom = before == p.stage() ? -1 : before ;
    }

    public boolean isOnDisplay( Painting p ) {
        return p.pin().what() == shown && ( shown != Shown.STAGE || p.stage() == stage ) ;
    }

    private void forgetPainting( String image ) {
        added.remove( image ) ;
        hidden.remove( image ) ;
        if( image.equals( sketch ) ) sketch = null ;
    }

    private void leaveOrder( String image ) {
        order = order.stream().filter( k -> !k.equals( image ) ).toList() ;
    }

    private void readPaintings() {
        PaintingsFile.Choice c = PaintingsFile.Choice.NONE ;
        try {
            if( open != null ) c = PaintingsFile.read( open.folder() ) ;
        }
        catch( IOException e ) {
            // the file is put aside if something is changed
        }
        sketch = c.sketch() ;
        order  = c.order() ;
        added.clear() ;
        added.addAll( c.added() ) ;
        hidden.clear() ;
        hidden.addAll( c.hidden() ) ;
    }

    private void firePaintings() {
        fire( new TutorEvent.PaintingsChanged() ) ;
    }

    // ---------------- Picture in picture ----------------

    /** The small windows' pictures by the windows' ids, oldest first. */
    public Map<Integer, Pin> getPins() {
        return Collections.unmodifiableMap( new LinkedHashMap<>( pins ) ) ;
    }

    public boolean isPinShowing() {
        return pinShowing ;
    }

    /** Shows this picture in another small window. */
    public void pin( Pin p ) {
        if( !has( p ) ) return ;
        pins.put( nextPin++, p ) ;
        pinShowing = true ;
        firePins() ;
    }

    /** Changes the picture in one small window. */
    public void setPin( int id, Pin p ) {
        if( !pins.containsKey( id ) || !has( p ) ) return ;
        pins.put( id, p ) ;
        firePins() ;
    }

    /** Closes one small window. */
    public void unpin( int id ) {
        if( pins.remove( id ) == null ) return ;
        if( pins.isEmpty() ) pinShowing = false ;
        firePins() ;
    }

    /** Shows or hides all the small windows; if there are none, showing them makes one with the final painting. */
    public void setPinShowing( boolean b ) {
        if( b == pinShowing ) return ;
        pinShowing = b ;
        if( b ) needPin() ;
        firePins() ;
    }

    private void needPin() {
        if( pins.isEmpty() && open != null ) pins.put( nextPin++, has( Pin.FINAL ) ? Pin.FINAL : new Pin( Shown.STAGE, lastStage() ) ) ;
    }

    /** A pin's picture file; empty if there is none. */
    public Optional<File> file( Pin p ) {
        if( !has( p ) ) return Optional.empty() ;
        return Optional.of( open.file( p.what() == Shown.STAGE ? getStages().get( p.stage() ) : picture( p.what() ).get() ) ) ;
    }

    private boolean has( Pin p ) {
        return p != null && open != null && ( p.what() == Shown.STAGE ? p.stage() < getStages().size() : picture( p.what() ).isPresent() ) ;
    }

    private void firePins() {
        fire( new TutorEvent.PinsChanged( pinShowing ) ) ;
    }

    // ---------------- Playing ----------------

    public boolean isPlaying() {
        return playing ;
    }

    public boolean canPlay() {
        return getListed().size() > 1 ;
    }

    /** Plays on from the current stage, or from the start if it is the last; or pauses. */
    public void togglePlay() {
        if( !canPlay() ) return ;
        if( playing ) {
            setPlaying( false ) ;
            return ;
        }
        if( step( stage, 1 ) < 0 )          first() ;
        else if( shown != Shown.STAGE )     showStage( stage ) ;
        setPlaying( true ) ;
    }

    public double getSecondsPerPicture() {
        return SPEEDS.get( speed ) ;
    }

    /** Sets the speed nearest to this. */
    public void setSecondsPerPicture( double s ) {
        int best = 0 ;
        for( int i = 1; i < SPEEDS.size(); i++ ) {
            if( Math.abs( SPEEDS.get( i ) - s ) < Math.abs( SPEEDS.get( best ) - s ) ) best = i ;
        }
        setSpeed( best ) ;
    }

    public void slower() { setSpeed( speed - 1 ) ; }
    public void faster() { setSpeed( speed + 1 ) ; }

    public boolean canSlow()  { return speed > 0 ; }
    public boolean canSpeed() { return speed < SPEEDS.size() - 1 ; }

    private void setSpeed( int s ) {
        s = Math.max( 0, Math.min( SPEEDS.size() - 1, s ) ) ;
        if( s == speed ) return ;
        speed = s ;
        firePlayback() ;
    }

    private void setPlaying( boolean p ) {
        if( p == playing ) return ;
        playing = p ;
        firePlayback() ;
    }

    private int lastStage() {
        return Math.max( 0, getStages().size() - 1 ) ;
    }

    private void firePicture() {
        fire( new TutorEvent.PictureChanged( shown, stage ) ) ;
    }

    private void firePlayback() {
        fire( new TutorEvent.PlaybackChanged( playing, getSecondsPerPicture() ) ) ;
    }

    private void fire( TutorEvent e ) {
        for( TutorListener l : listeners ) l.modelChanged( e ) ;
    }
}
