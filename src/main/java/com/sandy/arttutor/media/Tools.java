package com.sandy.arttutor.media;

import java.io.BufferedReader ;
import java.io.File ;
import java.io.IOException ;
import java.io.InputStream ;
import java.io.InputStreamReader ;
import java.nio.charset.StandardCharsets ;
import java.util.ArrayDeque ;
import java.util.ArrayList ;
import java.util.Deque ;
import java.util.List ;
import java.util.Set ;
import java.util.concurrent.ConcurrentHashMap ;
import java.util.concurrent.CancellationException ;
import java.util.concurrent.ExecutionException ;
import java.util.concurrent.TimeUnit ;
import java.util.concurrent.TimeoutException ;
import java.util.function.BooleanSupplier ;
import java.util.function.Consumer ;

/** Finds and runs the command-line programs the app relies on: yt-dlp, ffmpeg and ffprobe. */
public final class Tools {

    private static final int ERROR_LINES = 6 ;

    /** Programs under way, stopped if the app exits before they end. */
    private static final Set<Process> RUNNING = ConcurrentHashMap.newKeySet() ;

    static {
        Runtime.getRuntime().addShutdownHook( new Thread( () -> RUNNING.forEach( Tools::stop ), "stop-tools" ) ) ;
    }

    private Tools() {}

    /**
     * Starts a program whose output is read as bytes; its messages are
     * dropped. End it with {@link #end}, which happens by itself on exit.
     */
    static Process start( List<String> command ) throws IOException {
        List<String> cmd = new ArrayList<>( command ) ;
        cmd.set( 0, find( cmd.get( 0 ) ) ) ;
        Process p = new ProcessBuilder( cmd ).redirectInput( ProcessBuilder.Redirect.from( new File( "/dev/null" ) ) )
                                             .redirectError( ProcessBuilder.Redirect.DISCARD ).start() ;
        RUNNING.add( p ) ;
        return p ;
    }

    static void end( Process p ) {
        if( p.isAlive() ) stop( p ) ;
        RUNNING.remove( p ) ;
    }

    /** Ends a program and those it started: politely, then by force if it hasn't gone within a second. */
    private static void stop( Process p ) {
        List<ProcessHandle> all = new ArrayList<>() ;
        try {
            p.descendants().forEach( all::add ) ;
        }
        catch( RuntimeException ignored ) {
            // the system wouldn't list them; the program itself must still be stopped
        }
        all.add( p.toHandle() ) ;
        all.forEach( ProcessHandle::destroy ) ;
        long end = System.nanoTime() + 1_000_000_000L ;
        for( ProcessHandle h : all ) {
            try {
                h.onExit().get( Math.max( 1, end - System.nanoTime() ), TimeUnit.NANOSECONDS ) ;
            }
            catch( InterruptedException e ) {
                h.destroyForcibly() ;
                Thread.currentThread().interrupt() ;
            }
            catch( ExecutionException | TimeoutException e ) {
                h.destroyForcibly() ;
            }
        }
    }

    /**
     * The full path of a program. Looks on the PATH and in the usual
     * Homebrew folders, which an app not started from a terminal doesn't have.
     */
    public static String find( String name ) throws IOException {
        List<String> dirs = new ArrayList<>() ;
        String path = System.getenv( "PATH" ) ;
        if( path != null ) dirs.addAll( List.of( path.split( File.pathSeparator ) ) ) ;
        dirs.addAll( List.of( "/opt/homebrew/bin", "/usr/local/bin", "/usr/bin" ) ) ;
        for( String d : dirs ) {
            File f = new File( d, name ) ;
            if( f.isFile() && f.canExecute() ) return f.getPath() ;
        }
        throw new IOException( name + " is not installed. Install it with: brew install " + ( name.startsWith( "ff" ) ? "ffmpeg" : name ) ) ;
    }

    /**
     * Runs a program to its end, passing on each line it prints.
     *
     * @param command   the program's name, then its arguments
     * @param onLine    takes each line of standard output, on another thread
     * @param cancelled checked a few times a second; when true the program is stopped
     * @throws IOException           if it fails, with the last lines of its error output
     * @throws CancellationException if it was cancelled
     */
    public static void run( List<String> command, Consumer<String> onLine, BooleanSupplier cancelled ) throws IOException {
        List<String> cmd = new ArrayList<>( command ) ;
        String name = cmd.get( 0 ) ;
        cmd.set( 0, find( name ) ) ;
        ProcessBuilder pb = new ProcessBuilder( cmd ).redirectInput( ProcessBuilder.Redirect.from( new File( "/dev/null" ) ) ) ;
        // yt-dlp looks for ffmpeg on the PATH itself
        pb.environment().merge( "PATH", "/opt/homebrew/bin:/usr/local/bin", ( a, b ) -> a + File.pathSeparator + b ) ;
        Process p = pb.start() ;
        RUNNING.add( p ) ;
        Deque<String> errors = new ArrayDeque<>() ;
        Thread out = reader( p.getInputStream(), onLine ) ;
        Thread err = reader( p.getErrorStream(), l -> {
            synchronized( errors ) {
                errors.addLast( l ) ;
                if( errors.size() > ERROR_LINES ) errors.removeFirst() ;
            }
        } ) ;
        try {
            while( !p.waitFor( 150, TimeUnit.MILLISECONDS ) ) {
                if( cancelled.getAsBoolean() ) throw new CancellationException() ;
            }
            out.join() ;
            err.join() ;
        }
        catch( InterruptedException e ) {
            Thread.currentThread().interrupt() ;
            throw new CancellationException() ;
        }
        finally {
            stop( p ) ;
            RUNNING.remove( p ) ;
        }
        if( cancelled.getAsBoolean() ) throw new CancellationException() ;
        if( p.exitValue() != 0 ) {
            String why ;
            synchronized( errors ) { why = String.join( "\n", errors ) ; }
            throw new IOException( why.isBlank() ? name + " failed (exit code " + p.exitValue() + ")" : why ) ;
        }
    }

    private static Thread reader( InputStream in, Consumer<String> onLine ) {
        Thread t = new Thread( () -> {
            try( BufferedReader r = new BufferedReader( new InputStreamReader( in, StandardCharsets.UTF_8 ) ) ) {
                for( String l ; ( l = r.readLine() ) != null ; ) onLine.accept( l ) ;
            }
            catch( IOException ignored ) {
                // the program was stopped
            }
        }, "tool-output" ) ;
        t.setDaemon( true ) ;
        t.start() ;
        return t ;
    }
}
