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
import java.util.Collection ;
import java.util.HashSet ;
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
    private final Set<String> collapsed = new LinkedHashSet<>() ;      // images
    private final Set<String> shownGroups = new LinkedHashSet<>() ;    // empty name for the stages in no group; no names for all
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

    /** The stages to go through. Always by their time in the video, whatever groups they are in. */
    public List<Integer> getListed() {
        Listing l = getListing() ;
        return IntStream.range( 0, getStages().size() ).filter( this::isInShownGroups )
                .filter( i -> l == Listing.ALL || isBookmarked( i ) == ( l == Listing.ONLY_BOOKMARKS ) ).boxed().toList() ;
    }

    /** Whether a stage is listed as far as bookmarks go, whatever its group. */
    public boolean isListedByBookmark( int i ) {
        Listing l = getListing() ;
        return l == Listing.ALL || isBookmarked( i ) == ( l == Listing.ONLY_BOOKMARKS ) ;
    }

    /** The listed stages' times in the video. */
    public List<Double> getListedTimes() {
        return getListed().stream().map( i -> getStages().get( i ).time() ).toList() ;
    }

    private void move( int by ) {
        int i = shown == Shown.STAGE ? step( stage, by ) : stage ;
        if( i >= 0 ) showStage( i ) ;
        else         setPlaying( false ) ;
    }

    private void toEnd( int way ) {
        List<Integer> l = getListed() ;
        if( !l.isEmpty() ) showStage( l.get( way < 0 ? 0 : l.size() - 1 ) ) ;
    }

    /** The nearest listed stage before or after this one; -1 for none. */
    private int step( int from, int by ) {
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
            if( p.what() != Shown.STAGE || p.equals( Pin.SO_FAR ) ) continue ;
            int i = left.indexOf( old.get( p.stage() ).image() ) ;
            if( i < 0 ) pins.remove( id ) ;
            else        pins.put( id, new Pin( Shown.STAGE, i ) ) ;
        }
        if( pins.isEmpty() ) pinShowing = false ;
        for( Picture p : old ) if( !left.contains( p.image() ) ) {
            bookmarks.remove( p.image() ) ;
            groupOf.remove( p.image() ) ;
            collapsed.remove( p.image() ) ;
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

    /** The bookmarked stages in the groups that are listed. */
    public List<Integer> getBookmarksInGroup() {
        return IntStream.range( 0, getStages().size() ).filter( k -> isBookmarked( k ) && isInShownGroups( k ) ).boxed().toList() ;
    }

    /** Which stages of the group are listed now: all of them if there would be none otherwise. */
    public Listing getListing() {
        int marked = getBookmarksInGroup().size() ;
        long all = IntStream.range( 0, getStages().size() ).filter( this::isInShownGroups ).count() ;
        return marked == 0 || listing == Listing.WITHOUT_BOOKMARKS && marked == all ? Listing.ALL : listing ;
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

    /** @param group empty for no group */
    private boolean isIn( int stage, String group ) {
        String g = groupOf( stage ) ;
        return group.isEmpty() ? g == null : group.equals( g ) ;
    }

    private String image( int stage ) {
        return getStages().get( stage ).image() ;
    }

    /**
     * Stages of one group that follow each other in the video. A group that is
     * left and come back to has several.
     *
     * @param group  empty for stages in no group
     * @param stages those listed
     */
    public record Block( String group, List<Integer> stages ) {}

    /** The listed stages in blocks, in order; no blocks if no stage is in a group. */
    public List<Block> getBlocks() {
        List<Block> l = new ArrayList<>() ;
        if( groupSize( "" ) == getStages().size() ) return l ;
        Set<Integer> listed = new HashSet<>( getListed() ) ;
        List<Integer> block = new ArrayList<>() ;
        for( int i = 0; i < getStages().size(); i++ ) {
            if( listed.contains( i ) ) block.add( i ) ;
            if( i + 1 < getStages().size() && java.util.Objects.equals( groupOf( i ), groupOf( i + 1 ) ) ) continue ;
            if( !block.isEmpty() ) l.add( new Block( groupOf( i ) == null ? "" : groupOf( i ), List.copyOf( block ) ) ) ;
            block.clear() ;
        }
        return l ;
    }

    public boolean isCollapsed( Block b ) {
        return b.stages().stream().allMatch( i -> collapsed.contains( image( i ) ) ) ;
    }

    /** Hides a block's stages under its group's name, or shows them. They are still gone through. */
    public void setCollapsed( Block b, boolean closed ) {
        setCollapsed( List.of( b ), closed ) ;
    }

    /** All that are listed. */
    public void setAllCollapsed( boolean closed ) {
        setCollapsed( getBlocks(), closed ) ;
    }

    private void setCollapsed( List<Block> l, boolean closed ) {
        for( Block b : l ) for( int i : b.stages() ) {
            if( closed ) collapsed.add( image( i ) ) ;
            else         collapsed.remove( image( i ) ) ;
        }
        fireGroups() ;
    }

    /** The groups listed, an empty name for the stages in none; no names if all stages are listed. */
    public Set<String> getShownGroups() {
        return Collections.unmodifiableSet( shownGroups ) ;
    }

    private boolean isInShownGroups( int stage ) {
        String g = groupOf( stage ) ;
        return shownGroups.isEmpty() || shownGroups.contains( g == null ? "" : g ) ;
    }

    /** Lists only these groups, and goes to their first stage unless one of theirs is on display. @param l as for getShownGroups */
    public void showGroups( Collection<String> l ) {
        List<String> some = l.stream().filter( g -> groupSize( g ) > 0 ).toList() ;
        if( some.isEmpty() && !l.isEmpty() ) return ;
        shownGroups.clear() ;
        shownGroups.addAll( some ) ;
        fireGroups() ;
        List<Integer> now = getListed() ;
        if( shown != Shown.STAGE || now.isEmpty() || now.contains( stage ) ) return ;
        setPlaying( false ) ;
        showStage( now.get( 0 ) ) ;
    }

    /** Lists a group along with those listed, or no longer. Without the last one, all stages are listed. */
    public void setGroupShown( String group, boolean b ) {
        Set<String> l = new LinkedHashSet<>( shownGroups ) ;
        if( b ? l.add( group ) : l.remove( group ) ) showGroups( l ) ;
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
        if( shownGroups.remove( from ) ) shownGroups.add( name ) ;
        fireGroups() ;
        return true ;
    }

    /** Its stages stay, in no group. */
    public void deleteGroup( String group ) {
        if( !groups.remove( group ) ) return ;
        groupOf.values().removeIf( group::equals ) ;
        fireGroups() ;
    }

    private Optional<String> named( String name ) {
        return groups.stream().filter( g -> g.equalsIgnoreCase( name.strip() ) ).findFirst() ;
    }

    /** As they are saved. */
    public GroupsFile.Groups getGroupsToSave() {
        return new GroupsFile.Groups( List.copyOf( shownGroups ), collapsed.stream().sorted().toList(), getGroups().stream().map( g -> new GroupsFile.Group( g,
                getStages().stream().map( Picture::image ).filter( i -> g.equals( groupOf.get( i ) ) ).toList() ) ).toList() ) ;
    }

    private void readGroups() {
        groups.clear() ;
        groupOf.clear() ;
        collapsed.clear() ;
        shownGroups.clear() ;
        if( open == null ) return ;
        try {
            GroupsFile.Groups r = GroupsFile.read( open.folder() ) ;
            for( GroupsFile.Group g : r.groups() ) {
                groups.add( g.name() ) ;
                for( String i : g.stages() ) groupOf.put( i, g.name() ) ;
            }
            for( String c : r.collapsed() ) {
                if( c.isEmpty() || groups.contains( c ) ) IntStream.range( 0, getStages().size() ).filter( i -> isIn( i, c ) ).forEach( i -> collapsed.add( image( i ) ) ) ;
                else                                      collapsed.add( c ) ;
            }
            shownGroups.addAll( r.shown() ) ;
            checkShownGroups() ;
        }
        catch( IOException e ) {
            // the file is put aside if something is changed
        }
    }

    /** Stops listing groups that have no stages left; lists all if none has. */
    private void checkShownGroups() {
        shownGroups.removeIf( g -> groups.isEmpty() || groupSize( g ) == 0 ) ;
    }

    private void fireGroups() {
        checkShownGroups() ;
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
        if( pins.isEmpty() && open != null ) pins.put( nextPin++, usualPin() ) ;
    }

    /** What a small window shows to begin with: the final painting, or the last stage if there is none. */
    public Pin usualPin() {
        return has( Pin.FINAL ) ? Pin.FINAL : new Pin( Shown.STAGE, lastStage() ) ;
    }

    /** A pin's picture file; empty if there is none. */
    public Optional<File> file( Pin p ) {
        if( !has( p ) ) return Optional.empty() ;
        return Optional.of( open.file( p.what() == Shown.STAGE ? getStages().get( p.equals( Pin.SO_FAR ) ? stage : p.stage() ) : picture( p.what() ).get() ) ) ;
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
