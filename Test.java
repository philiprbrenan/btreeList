//----------------------------------------------------------------------------------------------------------------------
// Test a java program.
// Philip R Brenan at appaapps dot com, Appa Apps Ltd Inc., 2026
//----------------------------------------------------------------------------------------------------------------------
// Either powerTwo or better powerOfTwo but not both as it is very confusing
package com.AppaApps.Silicon;                                                                                           // Btree in a block on the surface of a silicon chip.

import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.net.*;
import java.security.*;
import java.text.*;
import java.time.*;
import java.time.format.*;
import java.util.*;
import java.util.stream.*;
import java.util.zip.GZIPOutputStream;
import java.security.*;

//D1 Construct                                                                                                          // Test a java program describing a chip

public class Test                                                                                                       // Test a java program describing a chip
 {final static boolean                  github_action = "true".equals(System.getenv("GITHUB_ACTIONS"));                 // Whether we are on github
  final static boolean                        aws_run = folderExists("/home/ubuntu");                                   // Whether we are running on AWS
  final static boolean                      local_run = !github_action && !aws_run;                                     // Whether we are running locally
  final static long                             start = System.nanoTime();                                              // Start time
  final static String                      github_job = System.getenv("GITHUB_JOB");                                    // The job being run on github
  final static String               github_commit_sha = System.getenv("GITHUB_SHA");                                    // Github commit sha if running as a github action
  final static TreeSet<String>           filesWritten = new TreeSet<>();                                                // Files written
  final static TreeSet<String>          testsExecuted = new TreeSet<>();                                                // Tests executed
  final static TreeMap<String,Integer> testsStartHere = new TreeMap<>();                                                // The line number at which the tests start in each file so we can separate code written to test and code written to be tested
  final static int                  socketOpenRetries = 999;                                                            // Number of times to try and open a socket
  final static double             socketOpenRetryWait = 0.1;                                                            // Wait between socket open retries in seconds
  final static boolean               coverageAnalysis = false;                                                          // Enables coverage checks
  static       boolean                          debug = false;                                                          // Global debug flag
// Uncomment zz for methods not called analysis
// Uncomment z  for blocks not called analysis
  final static String        coverageAnalysisSubStart = "zz"+"();";                                                     // A string indicating the start of a subroutine - method entries only
//final static String        coverageAnalysisSubStart = "z"+"();";                                                      // Any labeled statement
  static final TreeMap<String, Integer>      coverage = new TreeMap<>();                                                // Count of how many times each line has been executed

  static boolean              stopShouldThrowStopTest = false;                                                          // Stop should throw an exception rather than actually stopping - useful during testing to confirm that errors are detected
  static int                        currentTestNumber = 0;                                                              // Current test being run
  static long                         currentTestTime = System.nanoTime();                                              // Time current test started
  static int             testsPassed = 0, testsFailed = 0;                                                              // Number of tests passed and failed

  static String []                      mainArguments;                                                                  // Arguments at start
  static int                           runTestCurrent = 0;                                                              // The current test
  final  static String                        runTest = "runTest=";                                                     // Request a test by number
  static double elapsedTime (Long Start) {return (System.nanoTime() - Start) / 1_000_000_000.0;}                        // Elapsed time in seconds since start
  static Stack<UnixDomainServer.SocketAndPath> clientSocketsOpened = new Stack<>();                                     // Record the sockets opened by unix domain server

  Test () {testsStartHere(); clientSocketsOpened = new Stack<>();}                                                      // Constructor

  Test Test () {return this;}                                                                                           // Instance

//D1 String routines                                                                                                    // String routines

  public static String f (String format, Object...args)                                                                 // Alias for String.format
   {return String.format(format, args);
   }

  static String binaryString (int n, int width)                                                                         // Convert an integer to a binary string of specified width
   {final String b = "0".repeat(width)+Long.toBinaryString(n);
    return b.substring(b.length() - width);
   }

  static String   ones (int n) {return "1".repeat(n);}                                                                  // A string of ones
  static String  zeros (int n) {return "0".repeat(n);}                                                                  // A string of zeros

  static int longestLine (String s)                                                                                     // Longest line  in a string
   {int l = 0, i = 0, j = 0;
    for (; i < s.length(); i++, j++)
     {if (s.charAt(i) == '\n')
       {l = max(l, j);
        j = 0;
       }
     }
    return max(l, j);
   }

  static String joinStrings (Stack<String> S, String join)                                                              // Perl join
   {final StringJoiner t = new StringJoiner(join);
    for  (String s : S) t.add(s);
    return ""+t;
   }

  static String joinStringBuilders (Stack<StringBuilder> S, String join)                                                // Perl join
   {final Stack<String> t = new Stack<>();
    for(StringBuilder s: S) t.push(s.toString());
    return joinStrings(t, join);
   }

  static String joinStringBuilderLines (Stack<StringBuilder> S) {return joinStringBuilders(S, "\n");}

  static String joinStrings (Set<String> S, String join)                                                                // Perl join
   {final StringJoiner t = new StringJoiner(join);
    for (String s: S) t.add(s);
    return ""+t;
   }

  static String joinLines (Stack<String> S) {return joinStrings(S, "\n");}                                              // Perl join lines

  static String differentiateLines (int margin, String input)                                                           // Show differences between each line and its predecessor
   {final String[] L = input.split("\n");
    final int      N = L.length;
    if (N < 2) return input;                                                                                            // No action required

    final StringBuilder D = new StringBuilder(L[0]+'\n');                                                               // First line is all new

    for (int i = 1; i < N; i++)                                                                                         // Check each subsequent line against the prior one
     {final String a = L[i-1], b = L[i];
      final int    v = min(a.length(), b.length());                                                                     // Valid overlap

      if (v > margin)                                                                                                   // Something beyond the margin in the valid overlap
       {int c = 0;
        final StringBuilder d = new StringBuilder(b.substring(0, margin));                                              // Load the margin
        for (int j = margin; j < v; j++)                                                                                // Compare each character in the valid overlap with the previous one
         {final char A = a.charAt(j), B = b.charAt(j);
          if (A == B && (A == '0' || A == '1')) d.append('.');
          else                           { ++c; d.append(B);}
         }
        d.append(b.substring(v, b.length())+'\n');                                                                      // Remainder of current line outside valid overlap
        if (c > 0) D.append(d);
       }
      else D.append(b+'\n');                                                                                            // A short line that did not reach the margin
     }
    return ""+D;
   }

  static void writeProperties (String fileName, TreeMap<String,String> properties)                                      // Write a properties file
   {final StringBuilder s = new StringBuilder();                                                                        // Properties written out
    for (String k : properties.keySet())                                                                                // Each key
     {s.append(k.trim()+"="+properties.get(k).trim()+"\n");                                                             // One key=value per line
     }
    writeFile(fileName, s);                                                                                             // Write properties to file
   }

  static TreeMap<String,String> readProperties (String filename)                                                        // Parse a properties file
   {final Properties              properties = new Properties();                                                        // Properties parser
    final TreeMap<String, String> treeMap    = new TreeMap<> ();                                                        // TreeMap to store key-value pairs

    try (final FileInputStream f = new FileInputStream(filename))                                                       // Read file
     {properties.load(f);                                                                                               // Load properties from the file

      for (String key : properties.stringPropertyNames())                                                               // Insert key-value pair into TreeMap
       {treeMap.put(key.trim(), properties.getProperty(key).trim());                                                    // Normalize keys and values
       }
     }
    catch(Exception X)
     {stop("Unable to read properties:", X, traceBack(X));
     }
    return treeMap;                                                                                                     // Return treemap
   }

  static String md5Sum (String text)                                                                                    // Md5 sum of a string
   {try
     {final MessageDigest m = MessageDigest.getInstance("MD5");
      final byte[]        b = m.digest(text.getBytes("UTF-8"));
      return HexFormat.of().formatHex(b);
     }
    catch (Exception X)
     {stop("Unable to create md5 sum of text", X, traceBack(X));
     }
    return null;
   }

  static String md5Sum (int [] Array)                                                                                   // Md5 sum of an array of integers
   {try
     {final MessageDigest m = MessageDigest.getInstance("MD5");
      final StringBuilder s = new StringBuilder();
      for(int i = 0; i < Array.length; ++i) s.append(""+Array[i]);
      final byte[] b = m.digest((""+s).getBytes("UTF-8"));
      return HexFormat.of().formatHex(b);
     }
    catch (Exception X)
     {stop("Unable to create md5 sum of array.", X, traceBack(X));
     }
    return null;
   }

  static String md5SumFile(String File)                                                                                 // Md5 sum of the bytes in a file
   {try
     {return HexFormat.of().formatHex(MessageDigest.getInstance("MD5").digest(Files.readAllBytes(Path.of(File))));
     }
    catch (Exception X)
     {stop("Unable to create md5 sum of file:", File, X, traceBack(X));
     }
    return null;
   }

  static String ref (Object obj)                                                                                        // Print the address of an object
   {return Integer.toHexString(System.identityHashCode(obj));
   }

  static void replaceAll (StringBuilder S, String s, String t)                                                          // Replace all instances of a source string with a target string on a string builder
   {if (S == null || s == null || s.isEmpty() || t == null) return;
    int i = 0;
    while((i = S.indexOf(s, i)) != -1)
     {S.replace(i, i + s.length(), t);
      i += t.length();
     }
   }

  static String substitute (String A, String...Pairs)                                                                   // Substitute pairs of key values into a string
   {if (Pairs.length % 2 == 1) stop("Even number of key, values required");
    for (int i = 0; i < Pairs.length; i += 2) A = A.replace("{" + Pairs[i] + "}", Pairs[i+1]);
    return formatComments(A);
   }

  static String s (String A, String...Pairs)  {return substitute(A, Pairs);}                                            // Substitute pairs of key values into a string - short name

  static String formatComments(String Input)                                                                            // Vertically align comments in column 120 to the extent possible
   {if (max(Input.indexOf(" //"), Input.indexOf(" #")) == -1) return Input;                                             // Only format comments if there are some

    final int           N = 120 - 1;                                                                                    // Alignment column minus one because there is a space in front of each comment symbol
    final String []     L = Input.split("\\R", -1);                                                                     // Split input into lines
    final StringBuilder R = new StringBuilder();                                                                        // Result
    final String        f = "%-" + N + "s%s%n";
    for (String l : L)
     {final int c = max(l.indexOf(" //"), l.indexOf(" #"));
      if (c >= 0)
       {final String a = l.substring(0, c).stripTrailing();
        final String b = l.substring(c);
        R.append(f(f, a, b));
       }
      else R.append(l+"\n");
     }
    return (""+R).replaceFirst("\\R+$", "\n");
   }

  static String nws (Object S)                                                                                          // Normalize white space in a string describing an object
   {final String r = ""+S;                                                                                              // Get string description
    final String s = r.replaceAll("\\s*\\z", "\n").replaceAll("\\s+\\n", "\n").replaceAll("\\n+", "\n");                // Normalize white space
    return s;
   }

  static String dateTimeStamp ()                                                                                        // Date and time stamp to nanosecond
   {return ZonedDateTime.now(ZoneOffset.UTC).
      format(DateTimeFormatter.ISO_INSTANT).replace(":", "-");
   }

   static String dateTime ()                                                                                            // Date and time to second
    {return java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
    }

  static StringBuilder clearStringBuilder (StringBuilder S) {S.setLength(0);                               return S;}   // Clear a StringBuilder as java seems to have forgotten to provide this useful method
  static StringBuilder chompStringBuilder (StringBuilder S) {if (S.length() > 0) S.setLength(S.length()-1);return S;}   // Remove last character from a StringBuilder

  static String pad (String S, int Length)                                                                              // Pad a string to a specified length or to a multiple of half of said length
   {final int l = S.length(), L = Length, T = L / 2;                                                                    // Current length, minimum length, increments beyond minimum
    if      (l < L) return S+" ".repeat(L - l);                                                                         // Pad to specified length
    else if (l > L) return S+" ".repeat(T - ((l - L) % T));                                                             // Extend to a multiple of the specified increment
    return S;
   }

  static StringBuilder pad (StringBuilder S, int Length)                                                                // Pad a string builder to a specified length or to a multiple of half of said length
   {final int l = S.length(), L = Length, T = L / 2;                                                                    // Current length, minimum length, increments beyond minimum
    if      (l < L) S.append(" ".repeat(L - l));                                                                        // Pad to specified length
    else if (l > L) S.append(" ".repeat(T - ((l - L) % T)));                                                            // Extend to a multiple of the specified increment
    return S;
   }

  static String trimRight (String S) {return S.stripTrailing();}                                                        // Remove spaces at the end of a string if there are any

  static StringBuilder trimRight(StringBuilder S)                                                                       // Remove spaces at the end of a string builder if there are any
   {while (S.length() > 0 && S.charAt(S.length() - 1) == ' ') S.setLength(S.length() - 1);
    return S;
   }

  static String        trimRightAndPad (String        S, int Length) {return pad(trimRight(S), Length);}                // Remove spaces at the end of a string if there are any and pad to the specified length
  static StringBuilder trimRightAndPad (StringBuilder S, int Length) {return pad(trimRight(S), Length);}                // Remove spaces at the end of a string builder if there are any and pad to the specified length

  static String q (String S)                                                                                            // Quote a string
   {return "\"" + S
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "\\r")
        .replace("\t", "\\t")
        + "\"";
    }

  static String q (StringBuilder S) {return q(""+S);}                                                                   // Quote a string builder

  static boolean inJob (String Job) {return Job.equals(github_job);}                                                    // Whether we are running in the specified job in a github action

//D1 Numeric routines                                                                                                   // Numeric routines

  static int abs (int i) {return i >= 0 ? +i : -i;}                                                                     // Absolute value of integer

  static int ifs (String n)                                                                                             // Integer from string
   {final Integer i = Integer.valueOf(n);
    if (i == null) stop("Invalid integer;", n);
    return i;
   }

  static int max (int n, int...rest)                                                                                    // Maximum of some integers
   {int m = n;
    for (int i = 0; i < rest.length; i++) m = m < rest[i] ? rest[i] : m;
    return m;
   }

  static long max (long n, long...rest)                                                                                 // Maximum of some longs
   {long m = n;
    for (int i = 0; i < rest.length; i++) m = m < rest[i] ? rest[i] : m;
    return m;
   }

  static Integer maxInt (Integer n, Integer...rest)                                                                     // Maximum of some Integers with null acting as minus infinity
   {Integer m = n;
    for (int i = 0; i < rest.length; i++)                                                                               // Find a non null value to act as the initial maximum
     {if (m == null && rest[i] != null) m = rest[i];
     }
    if (m == null) return null;                                                                                         // All the values are null
    for (int i = 0; i < rest.length; i++)
     {m = rest[i] == null ? m : max(m, rest[i]);
     }
    return m;
   }

  static int min (int n, int...rest)                                                                                    // Minimum of some numbers
   {int m = n;
    for (int i = 0; i < rest.length; i++) m = m > rest[i] ? rest[i] : m;
    return m;
   }

  static Integer minInt (Integer n, Integer...rest)                                                                     // Minimum of some Integers with null acting as plus infinity
   {Integer m = n;
    for (int i = 0; i < rest.length; i++)                                                                               // Find a non null value to act as the initial minimum
     {if (m == null && rest[i] != null) m = rest[i];
     }
    if (m == null) return null;                                                                                         // All the values are null
    for (int i = 0; i < rest.length; i++)
     {m = rest[i] == null ? m : min(m, rest[i]);
     }
    return m;
   }

  static double max (double n, double...rest)                                                                           // Maximum number from a list of one or more numbers
   {double m = n;
    for (int i = 0; i < rest.length; ++i) m = m < rest[i] ? rest[i] : m;
    return m;
   }

  static double min (double n, double...rest)                                                                           // Minimum number from a list of one or more numbers
   {double m = n;
    for (int i = 0; i < rest.length; ++i) m = m > rest[i] ? rest[i] : m;
    return m;
   }

  static int nextPowerOfTwo (int n)                                                                                     // If this is a power of two return it, else return the next power of two greater than this number
   {int p = 1;
    for (int i = 0; i < Integer.SIZE; ++i, p *= 2) if (p >= n) return p;
    stop("Cannot find next power of two for", n);
    return -1;
   }

  static int prevPowerOfTwo (int n)                                                                                     // If this is a power of two return it, else return the previous power of two
   {int p = 1;
    if (n == 0) stop("No previous power of two for zero");
    for (int i = 0; i < Integer.SIZE; ++i, p *= 2) if (p*2 > n) return p;
    stop("Cannot find previous power of two for", n);
    return -1;
   }

  static int logTwo (int n)                                                                                             // Log 2 of containing power of 2
   {int p = 1;
    for (int i = 0; i < Integer.SIZE; ++i, p *= 2) if (p >= n) return i;
    stop("Cannot find log two for", n);
    return -1;
   }

  static int powerTwo (int n) {return 1 << n;}                                                                          // Power of 2

  static int powerOf (int a, int b)                                                                                     // Raise an integer to the specified power
   {int v = 1; for (int i = 0; i < b; ++i) v *= a; return v;
   }

  static int modZero (int i, int m) {return i % m  == 0 ? i : i + m - (i % m);}                                         // Next integer congruent to zero modulus the specified base

  static int hexToInt (String hex)                                                                                      // Convert a hexadecimal string to int
   {return Integer.parseInt(hex.replaceAll("[^0-9A-Fa-f]", ""), 16);
   }

  static int decToInt (String dec)                                                                                      // Convert a decimal string to int
   {return Integer.parseInt(dec.replaceAll("[^0-9]", ""));
   }

  static int sqrt (int Value)                                                                                           // Integer square root as an integer
   {if (Value < 0) stop("Sqrt of negative number:", Value);                                                             // Negative numbers rejected
    return (int)Math.sqrt(Value);
   }

  static long    lui (int Value)    {return Integer.toUnsignedLong(Value);}                                             // Treat an integer as unsigned and convert it to long to lock in the unsignedness
  static int roundUp (int X, int M) {return ((X + M - 1) / M) * M;}                                                     // Round an integer up to the next multiple if it is not already a multiple

//D1 Bit routines                                                                                                       // Routines operating on bits

  static boolean getBit (int  value, int index)              {return ((value >>> index) & 1) > 0;}                      // Extract a bit from an integer
  static int     setBit (int  value, int index)              {return value |  (1 << index);}                            // Set a bit in an integer
  static int     clrBit (int  value, int index)              {return value & ~(1 << index);}                            // Clear a bit in an integer
  static int     setBit (int  value, int index, boolean bit) {return bit ? setBit(value, index) : clrBit(value, index);}// Set or clear a bit in an integer

  static boolean getBit (long value, int index)              {return ((value >>> index) & 1l) > 0;}                     // Extract a bit from an integer
  static long    setBit (long value, int index)              {return value |  (1l << index);}                           // Set a bit in an integer
  static long    clrBit (long value, int index)              {return value & ~(1l << index);}                           // Clear a bit in an integer
  static long    setBit (long value, int index, boolean bit) {return bit ? setBit(value, index) : clrBit(value, index);}// Set or clear a bit in an integer

//D1 Array routines                                                                                                     // Routines operating on arrays

  static int[]range (int Limit)                                                                                         // Range of integers
   {final int[]r = new int[Limit];
    for (int i = 0; i < r.length; i++) r[i] = i;
    return r;
   }

  static int[]range (int Start, int Limit)                                                                              // Range of integers
   {final int[]r = new int[Limit - Start];
    for (int i = 0, j = Start; i < r.length; i++) r[i] = j++;
    return r;
   }

  static void reverseArray(Object[] array)                                                                              // Reverse an array in situ
   {final int N = array.length;
    for (int i = 0; i < N / 2; i++)
     {final Object temp = array[i];
      array[i] = array[N - 1 - i];
                 array[N - 1 - i] = temp;
     }
   }

  static void randomizeArray (Object[] array)                                                                           // Randomize an array
   {final Random random = new Random();
    for (int i = array.length - 1; i > 0; i--)
     {int j = random.nextInt(i + 1);
      Object temp = array[i];
                    array[i] = array[j];
                               array[j] = temp;
     }
   }

//D1 Traceback                                                                                                          // Trace back so we know where we are

  static String fullTraceBack (Exception e)                                                                             // Get a full stack trace that we can use in Geany
   {final StackTraceElement[]  t = e.getStackTrace();
    final StringBuilder        b = new StringBuilder();
    if (e.getMessage() != null)b.append(e.getMessage()+'\n');

    for(StackTraceElement s : t)
     {final String f = s.getFileName();
      final String c = s.getClassName();
      final String m = s.getMethodName();
      final String l = String.format("%04d", s.getLineNumber());
      b.append("  "+f+":"+l+":"+m+'\n');
     }
    return b.toString();
   }

  static String traceBack (Exception e)                                                                                 // Get an abbreviated stack trace that we can use in Geany
   {final int Skip = 1;
    final StackTraceElement[]  t = e.getStackTrace();
    final StringBuilder        b = new StringBuilder();
    if (e.getMessage() != null)b.append(e.getMessage()+'\n');

    int skipped = 0;
    for(StackTraceElement s : t)
     {final String f = s.getFileName();
      final String c = s.getClassName();
      final String m = s.getMethodName();
      final String l = String.format("%04d", s.getLineNumber());
      if (f.equals("Main.java")   ||
          f.equals("Method.java") ||
          f.equals("DirectMethodHandleAccessor.java")) {}
      else if (skipped < Skip) ++skipped;
//    else if (m.equals("<init>")) {}
      else b.append("  "+f+":"+l+":"+m+'\n');
     }
    return b.toString();
   }

  static String traceBack ()   {return traceBack(new Exception());}                                                     // Get a stack trace that we can use in Geany

  static String traceDdd ()                                                                                             // Locate line associated with a say statement
   {final StackTraceElement[]  t = new Exception().getStackTrace();
    for(int i = 0; i < t.length; ++i)
     {if (t[i].getMethodName().equals("ddd"))
       {final StackTraceElement s = t[i+1];
        final String f = s.getFileName();
        final String m = s.getMethodName();
        final String l = String.format("%04d", s.getLineNumber());
        return f+":"+l+":";
       }
     }
    return "";
   }

  static String testName ()                                                                                             // Name of the current test
   {final StackTraceElement[] T = Thread.currentThread().getStackTrace();                                               // Current stack trace
    for (StackTraceElement t : T)                                                                                       // Locate deepest method that starts with test
     {final String c = t.getMethodName();
      if (c.matches("\\Atest_.*\\Z"))
       {final String n = c.replaceAll("\\Atest_", "");
        testsExecuted.add(n);                                                                                           // Record tests executed as a side effect
        return n;
       }
     }
    return null;                                                                                                        // Not called in a test
   }

  static String positionInTest ()                                                                                       // Position in a test in geany clickable format
   {final StackTraceElement[]t = new Exception().getStackTrace();
    for(int i = 0; i < t.length; ++i)
     {final String m = t[i].getMethodName();
      if (m.matches("\\Atest_.*\\Z"))
       {final StackTraceElement s = t[i-1];
        final String f = s.getFileName();
        final String l = String.format("%04d", s.getLineNumber());
        return f+":"+l+":"+m;
       }
     }
    stop("Not called in a test");
    return null;
   }

  static String traceTest ()                                                                                            // Trace back showing the current position in a test
   {final StackTraceElement[]t = new Exception().getStackTrace();                                                       // Trace back actual
    final StringBuilder      S = new StringBuilder();                                                                   // Trace back recorded
    final String             F = mainFileName();                                                                        // Main file
    final int                L = testsStartHere.get(F);                                                                 // Boundary between test and production code in main file
    for(int i = 0; i < t.length; ++i)
     {final StackTraceElement s = t[i];
      final String f = s.getFileName();
      final String m = s.getMethodName();
      final int    l = s.getLineNumber();
      if (f.equals(F) && l > L) return ""+S;                                                                            // We have reached some test code in the main file
      if (f.equals(F)) S.append(f+":"+l+":"+m+"\n");
     }
    stop("Not called from a test");
    return null;
   }

  static double elapsedTime ()                                                                                          // Elapsed time since last call or start of run
   {final double  d = elapsedTime(currentTestTime);
    currentTestTime = System.nanoTime();
    return d;
   }

  static void sayCurrentTestName () {say(f("%2d %8.2f", ++currentTestNumber, elapsedTime()), testName());}              // Name of the current test

  static String testLine()                                                                                              // Locate line associated with the current test
   {final StackTraceElement[] t = Thread.currentThread().getStackTrace();
    final String T = testName();                                                                                        // Current test name
    for(int i = 0; i < t.length; ++i)
     {final StackTraceElement s = t[i];
      if (s.getMethodName().equals(T))
       {final String f = s.getFileName();
        final String m = s.getMethodName();
        final String l = String.format("%04d", s.getLineNumber());
        return f+":"+l+":";
       }
     }
    return null;
   }

  static String camelCaseCaller ()                                                                                      // Looks for the first method written in camel case
   {final StackTraceElement[] T = Thread.currentThread().getStackTrace();                                               // Current stack trace
    for (StackTraceElement t : T)                                                                                       // Locate deepest method with a name written in camel case
     {final String c = t.getMethodName();
      if (c.matches("\\A.*_.*\\Z")) return c;
     }
    return null;                                                                                                        // No method written in camel case
   }

  static String callerName ()                                                                                           // Looks for the first method above this one that is not an initializer of a class
   {final StackTraceElement[] T = Thread.currentThread().getStackTrace();                                               // Current stack trace
    for (StackTraceElement t : T)
     {final String c = t.getMethodName();
      if (c.matches("\\AcallerName|<init>|getStackTrace\\z")) continue;                                                 // Skip known methods
      return c;                                                                                                         // First method above is the caller
     }
    return null;                                                                                                        // No such method
   }

  static String sourceFileName ()                                                                                       // Name of source file calling this method
   {final StackTraceElement e = Thread.currentThread().getStackTrace()[2];                                              // 0 is getStackTrace, 1 is this routine, 2 is calling method
    return e.getFileName();
   }

  static String mainFileName ()                                                                                         // Name of file containing main program for this method
   {final StackTraceElement[]E = Thread.currentThread().getStackTrace();
    final StackTraceElement  e = E[E.length-1];
    return e.getFileName();
   }

  static String callerFileAndLine3 ()                                                                                   // Locate file and line number of caller of caller
   {final StackTraceElement[] t = Thread.currentThread().getStackTrace();
    if (t.length < 4) return null;
    final StackTraceElement s = t[3];
    final String f = s.getFileName();
    final String m = s.getMethodName();
    final String l = String.format("%04d", s.getLineNumber());
    return f+" "+m+" "+l;
   }

  static String traceComment ()                                                                                         // Trace back comment
   {final StackTraceElement[] t = Thread.currentThread().getStackTrace();
    final StringBuilder       S = new StringBuilder();

    for(StackTraceElement s : t)
     {final String m = s.getMethodName();
      if (m.equals("traceComment") || m.equals("getStackTrace")) continue;
      final String f = s.getFileName();
      final int    l = s.getLineNumber();
      S.append(f("%s:%04d:%s; ", f, l, m));
     }
    return " /* "+S+" */";                                                                                              // Finish a statement and show where it came from
   }

//D1 Coverage                                                                                                           // Analyze code coverage

  static void z()                                                                                                       // A line that is being executed
   {final String s = callerFileAndLine3 ();                                                                             // File method line
    Integer c = coverage.get(s);
    coverage.put(s, c == null ? 1 : c+1);
   }

  static void zz()                                                                                                      // A subroutine that is being executed
   {final String s = callerFileAndLine3 ();                                                                             // File method line
    Integer c = coverage.get(s);
    coverage.put(s, c == null ? 1 : c+1);
   }

  static class LineCount                                                                                                // Line count
   {final String line;
    final int count;
    LineCount (String Line, int Count) {line = Line; count = Count;}
   }

  static void printMostExecuted (Stack<LineCount> stack, String line, int n)                                            // Print a most frequently executed subroutine as in: 9843 Btree.java leafSize 0124
   {final String[]s = line.split("\\s");
    stack.push(new LineCount(String.format("%s:%s:%s", s[0], s[2], s[1]), n));
   }

  final static String coverageAnalysisBlock = "z();";                                                                   // A string indicating the start of a block
  static void coverageAnalysis (String source, int top)                                                                 // Coverage analysis: unexecuted lines and lines most frequently executed in the specified file in a Geany clickable format.
   {final Stack<String> sourceLines = readFile(source);                                                                 // Lines of source from indicated file
    final Stack<String> notExecuted = new Stack<>();                                                                    // Lines not executed
    final TreeSet<Integer> executed = new TreeSet<>();                                                                  // Lines executed

    for (String s : coverage.keySet())                                                                                  // Find lines that executed the line executed indicator function
     {final String[]fml = s.split("\\s+");
      if (fml[0].equals(source)) executed.add(Integer.parseInt(fml[2]));
     }

    for (int i = 1; i <= sourceLines.size(); i++)                                                                       // Lines not executed in this file
     {final String line = sourceLines.elementAt(i-1);
      if (line.contains(coverageAnalysisBlock))                                                                         // Line has been marked as executable
       {if (!executed.contains(i))                                                                                      // Line has not been executed
         {notExecuted.push(""+source+":"+i+":");
         }
       }
     }
    if (notExecuted.size() > 0)                                                                                         // Lines not executed
     {say("Not executed");
      for (int i = 1; i <= notExecuted.size(); i++)                                                                     // Not executed lines as a table
       {say(notExecuted.elementAt(i-1));
       }
     }
    else say("All lines executed");                                                                                     // All lines were executed

    if (top > 0)                                                                                                        // Most frequently executed
     {final Stack<LineCount> lc = new Stack<>();                                                                        // Lines executed most frequently
      coverage.entrySet().stream()                                                                                      // Find most frequently executed lines
       .sorted((e1, e2) -> e2.getValue().compareTo(e1.getValue()))                                                      // Sort by value in descending order
       .limit(top)                                                                                                      // Take the most frequent elements
       .forEach(e -> printMostExecuted(lc, e.getKey(), e.getValue()));                                                  // Print each entry

      int w = 1; for (LineCount l: lc) w = max(w, l.line.length());                                                     // Maximum width of line executed specification
      final String f = "%-" + w + "s";
      say(String.format(f+"  %12s  %4s", "Most Executed", "Count", "#"));

      final int N = min(w, lc.size());
      for (int i = 1; i <= N; i++)                                                                                      // Print lines executed most frequently
       {final LineCount l = lc.elementAt(i-1);
        final String    c = NumberFormat.getInstance().format(l.count);
        say(String.format(f+"  %12s  %4d", l.line, c, i));
       }
     }
   }

  static boolean coverageExecuted (String file, Integer line,                                                           // Coverage analysis: check that a line was executed
    TreeMap<String,TreeMap<Integer,Integer>> executed)
   {if (!executed.containsKey(file)) return false;                                                                      // Nothing in this file was ever executed
    final TreeMap<Integer,Integer> e = executed.get(file);
    return e.containsKey(line);                                                                                         // Whether this line in this file was executed
   }

  static void coverageAnalysis (int top, String...Ignore)                                                               // Coverage analysis: lines not executed and the lines most frequently executed over all files encountered in a Geany clickable format.  For a file to be included in the coverage analysis one of the functions: z() or zz() function must have been made to bring that file to our attention.
   {final TreeMap<String,TreeSet<Integer>> notExecuted      = new TreeMap<>();                                          // File, lines not executed
    final TreeMap<String,TreeMap<Integer,Integer>> executed = new TreeMap<>();                                          // Lines executed
    final TreeSet<String> ignore                            = new TreeSet<>();
    for (String s : Ignore) ignore.add(s);                                                                              // Files to be ignored

    for (String s : coverage.keySet())                                                                                  // Find lines that executed the line executed indicator function
     {final String[]fml = s.split("\\s+");
      final String f = fml[0];                                                                                          // The file containing the line executed
      final String m = fml[1];                                                                                          // Method name
      final int    l = Integer.parseInt(fml[2]);                                                                        // Line number
      if (!executed.containsKey(f))
       {executed.put(f, new TreeMap<Integer,Integer>());
       }
      final TreeMap<Integer,Integer> e = executed.get(f);
      if (e.containsKey(l)) e.put(l, e.get(l)+1); else e.put(l, 1);                                                     // Add or update the number of times this line was executed
     }

    for (String source: executed.keySet())                                                                              // The files encountered
     {if (ignore.contains(source)) continue;                                                                            // Ignore specified files
      final Stack<String> sourceLines = readFile(source);                                                               // Lines of source code from a file encountered
      for (int l = 1; l <= sourceLines.size(); l++)                                                                     // Lines not executed in this file
       {final String line = sourceLines.elementAt(l-1);
        final String search = coverageAnalysisSubStart;
        if (line.contains(search) && !coverageExecuted(source, l, executed))                                            // Line has been marked as executable but was not executed
         {final TreeSet<Integer> c = notExecuted.containsKey(source) ? notExecuted.get(source) : new TreeSet<>();
          c.add(l);
          notExecuted.put(source, c);
         }
       }
     }

    if (notExecuted.size() > 0)                                                                                         // Some marked lines/methods were not executed
     {say("Not executed");
      for (String f: notExecuted.keySet())                                                                              // The files containing lines that have not been executed
       {for (Integer i : notExecuted.get(f)) say(f+":"+i+":");                                                          // Not executed lines
       }
     }
    else                                                                                                                // All marked lines/methods were executed
     {final int s = executed.size();
      if (s > 0 ) say("All", s, "methods executed");                                                                    // One or marked lines or methods
      else        say("No methods selected for coverage analysis");                                                     // No marked lines or methods so coverage is not testing anything
     }

    if (executed.size() > 0 && top > 0)                                                                                 // Most frequently executed
     {final Stack<LineCount> lc = new Stack<>();                                                                        // Lines executed most frequently
      coverage.entrySet().stream()                                                                                      // Find most frequently executed lines
       .sorted((e1, e2) -> e2.getValue().compareTo(e1.getValue()))                                                      // Sort by value in descending order
       .limit(top)                                                                                                      // Take the most frequent elements
       .forEach(e -> printMostExecuted(lc, e.getKey(), e.getValue()));                                                  // Print each entry

      int w = 1; for (LineCount l: lc) w = max(w, l.line.length());                                                     // Maximum width of line executed specification
      final String f = "%-" + w + "s";
      say(String.format(f+"  %12s  %4s", "Most Executed", "Count", "#"));

      final int N = min(w, lc.size());
      for (int i = 1; i <= N; i++)                                                                                      // Print lines executed most frequently
       {final LineCount l = lc.elementAt(i-1);
        final String    c = NumberFormat.getInstance().format(l.count);
        say(String.format(f+"  %12s  %4d", l.line, c, i));
       }
     }
   }

//D1 Files                                                                                                              // Operations on files

  static Long fileSize (String file)                                                                                    // Size of a file
   {final Path path = Path.of(file);
    try
     {return Files.size(path);
     }
    catch (IOException e)
     {return null;
     }
   }

  static Long fileCompare (String a, String b)                                                                          // Compare two files
   {final Path A = Path.of(a);
    final Path B = Path.of(b);
    try
     {return Files.mismatch(A, B);
     }
    catch (IOException e)
     {return null;
     }
   }

  class FileCompareAndLocate                                                                                            // Compare two files A, B line by line and return the last instance of a line starting with last before their point of divergence or null if file B is a prefix of file A
   {final String last = "Location: ";                                                                                   // Locator string identifying the nest section of the log
    final String fileA, fileB;
    int    line       = 0;                                                                                              // Line in the log at which the first failure as detected
    boolean matches   = false;                                                                                          // Whether the two files match or not
    String location   = null;                                                                                           // Last location record prior to point of failure
    final int N = 10;                                                                                                   // Number of lines before and after error point
    final Deque<Match> q = new ArrayDeque<>(2*N);                                                                       // The last so many lines before and after the point of failure

    class Match                                                                                                         // Record pairs of lines from the Java trace and the Verilog trace
     {final String  a, b;
      final int     line;
      final boolean ahead;
      Match (int Line, String A, String B)
       {line = Line; a = A; b = B; ahead = false;
       }
      Match (int Line, String A, String B, boolean Ahead)
       {line = Line; a = A; b = B; ahead = Ahead;
       }
     }


    FileCompareAndLocate (String a, String b)                                                                           // Compare two files A, B line by line and return the last instance of a line starting with last before their point of divergence or null if file B is a prefix of file A
     {fileA = a; fileB = b;
      final Path A = Path.of(a);
      final Path B = Path.of(b);

      try
       (final Stream<String> sa = Files.lines(A);
        final Stream<String> sb = Files.lines(B)
       )
       {final Iterator<String> ia = sa.iterator();
        final Iterator<String> ib = sb.iterator();
        while (ia.hasNext() && ib.hasNext())                                                                            // Read files line by line
         {final String aa = ia.next();
          final String bb = ib.next();
          ++line;
          if (q.size() >= N) q.removeFirst();
          q.addLast(new Match(line, aa, bb));

          if (aa.startsWith(last))                                                                                      // Found a location record
           {location = aa.substring(last.length()).replaceAll("\\|", "\n");
           }
          else if (!aa.equals(bb))                                                                                      // Found a differing line which is not a location line
           {for (int i = 1; i <= N && ia.hasNext() && ib.hasNext(); ++i)
             {q.addLast(new Match(line+i, ia.next(), ib.next(), true));
             }
            return;
           }
         }
        if (ib.hasNext())                                                                                               // File A has terminated earlier than B so no match
         {return;
         }
        matches = true;                                                                                                 // Files are identical
       }
      catch (IOException X)
       {stop("Unable to compare files:", a, b, X, traceBack(X));
       }
     }
   }

  static Stack<String> readFile (String FilePath)                                                                       // Read a file into stack of strings
   {try
     {final Stack<String> S = new Stack<>();
      for(String s:  Files.readAllLines(Paths.get(FilePath))) S.push(s);
      return S;
     }
    catch (Exception X)
     {stop("Unable to read file:", FilePath, X, traceBack(X));
     }
    return null;
   }

  static String readFileAsString (String FilePath)                                                                      // Read a file into a string
   {final Stack<String> s = readFile(FilePath);
    return joinLines(s);
   }

  static String tempFile ()                                                                                             // Create a temporary file
   {try  {return ""+File.createTempFile("zzz", "111");}
    catch(Exception X) {stop("Unable to make temporary file:", X, traceBack(X));}
    return null;
   }

  static void appendFile (String FilePath, StringBuilder String)                                                        // Append a string builder to a file
   {try
     {makePath(folderName  (FilePath));
      Files.write(Paths.get(FilePath), (""+String).getBytes(), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
      filesWritten.add     (FilePath);
     }
    catch (Exception X)
     {stop("Unable to append to file:", FilePath, X, traceBack(X));
     }
   }

  static void appendFile (String FilePath, String String)                                                               // Append a string to a file
   {appendFile(FilePath, new StringBuilder(String));
   }

  static void addToFile (String Target, String Source)                                                                  // Append the source file to the target file
   {try
     {Files.write(Path.of(Target), Files.readAllBytes(Path.of(Source)), StandardOpenOption.APPEND);
     }
    catch (Exception X)
     {stop("Unable to add this file to the file specified:", Source, Target, X, traceBack(X));
     }
   }

  static String writeFile (String FilePath, StringBuilder String)                                                       // Write a string builder to a file
   {try
     {final String p = folderName(FilePath);
      if (p != null) makePath(p);
      Files.write(Paths.get(FilePath), String.toString().getBytes());
      filesWritten.add(FilePath);
     }
    catch (Exception X)
     {stop("Unable to write to file:", FilePath, X, traceBack(X));
     }
    return FilePath;
   }

  static String writeFile (String FilePath, String String)                                                              // Write a string to a file
   {return writeFile(FilePath, new StringBuilder(String));
   }

  static String deleteFile (String FilePath, boolean required)                                                          // Delete a file
   {try
     {Files.delete(Paths.get(FilePath));
     }
    catch (Exception X)
     {if (required) stop("Cannot delete file", FilePath, X, traceBack(X));
     }
    return FilePath;
   }

  static String deleteFile (String FilePath) {return deleteFile(FilePath, false);}

  static String makePath (String Folder)                                                                                // Make a path
   {try
     {Files.createDirectories(Paths.get(Folder));
     }
    catch (FileAlreadyExistsException X)
     {stop("Cannot make path", Folder, X, traceBack(X));
     }
    catch (Exception X)
     {stop("Cannot make path", Folder, X, traceBack(X));
     }
    return Folder;
   }

  static Stack<Path> findFiles (String FilePath)                                                                        // Find all files in and below a folder
   {final Stack<Path> files = new Stack<>();
    try
     {final Path dir = Paths.get(FilePath);
      Files.walk(dir).filter(Files::isRegularFile).forEach(files::push);
      final List<Path> f = new ArrayList<>(files);
      Collections.sort(f);
      files.clear();
      files.addAll(f);
     }
    catch (Exception e) {}
    return files;
   }

  static void deleteAllFiles (String FilePath, int Limit)                                                               // Delete files and folders in the specified folder and its sub folders if the number of such files is less than the limit specified
   {final Path dir = Paths.get(FilePath);                                                                               // Specify the directory path
    final int[]limits = {Limit};
    final int N = findFiles(FilePath).size();
    if (N > Limit)                                                                                                      // Check that the request would not result in the deletion of an unexpectedly large number of files
     {stop("Delete request would delete "+N+
       " files, which is more than the specified limit of: "+Limit+
       " files under folder:\n"+FilePath);

     }
    try
     {Files.walkFileTree(dir, new SimpleFileVisitor<Path>()
       {public FileVisitResult visitFile
         (Path file, BasicFileAttributes attrs) throws IOException
         {Files.delete(file);
          return FileVisitResult.CONTINUE;
         }
        public FileVisitResult postVisitDirectory
         (Path dir, IOException exc) throws IOException
         {Files.delete(dir);                                                                                            // Delete the folder
          return FileVisitResult.CONTINUE;
         }
       });
     }
    catch (NoSuchFileException        X) {}                                                                             // Folder does not exist
    catch (DirectoryNotEmptyException X) {}                                                                             // Folder exists but is not empty
    catch (Exception                  X)
     {stop("Unable to find files under:", FilePath, X, traceBack(X));
     }
   }

  static boolean fileExists (String FilePath)                                                                           // Check whether a file exists
   {final Path p = Paths.get(FilePath);
    return Files.exists(p) && Files.isReadable(p);
   }

  static boolean folderExists (String folder)                                                                           // Check whether a folder exists
   {final Path p = Paths.get(folder);
    return Files.exists(p) && Files.isDirectory(p);
   }

  static String fileName (String FilePath)                                                                              // Get the file name from a file path name
   {return Paths.get(FilePath).getFileName().toString();
   }

  static String folderName (String FilePath)                                                                            // Get the folder name from a file path name
   {final Path p = Paths.get(FilePath).getParent();
    if (p == null) return null;
    return p.toString() + "/";
   }

  static String fileExt (String FilePath)                                                                               // Get the extension name from a file path name
   {final int p = FilePath.lastIndexOf(".");
    return p > 0 && p < FilePath.length() - 1 ? FilePath.substring(p + 1) : null;
   }

  static String fe (String...Names)                                                                                     // Join file name components to make a file name with an extension
   {final StringBuilder f = new StringBuilder();
    final int N = Names.length;
    for (int i = 0; i < N-2; i++)
     {f.append(Names[i]) ;
      while(f.length() > 0 && f.charAt(f.length()-1) == '/') f.setLength(f.length()-1);
      f.append("/");
     }
    return ""+f+Names[N-2]+"."+Names[N-1];
   }

  static String fn (String...Names)                                                                                     // Join file name components to make a file name
   {final StringBuilder f = new StringBuilder();
    final int N = Names.length;
    for (int i = 0; i < N-1; i++)
     {f.append(Names[i]) ;
      while(f.length() > 0 && f.charAt(f.length()-1) == '/') f.setLength(f.length()-1);
      f.append("/");
     }
    return ""+f+Names[N-1];
   }

  static String fp (String...Names)                                                                                     // Join file name components to make a file path
   {final StringBuilder f = new StringBuilder();
    final int N = Names.length;
    for (int i = 0; i < N; i++)
     {f.append(Names[i]) ;
      while(f.length() > 0 && f.charAt(f.length()-1) == '/')
       {f.setLength(f.length()-1);
       }
      f.append("/");
     }
    return ""+f;
   }

  @SafeVarargs @SuppressWarnings("varargs") static <T> T[] makeArray(T First, T...Rest)                                 // Make a single array out of an element and array of elements
   {final T[] result = Arrays.copyOf(Rest, Rest.length + 1);
    System.arraycopy(Rest, 0, result, 1, Rest.length);
    result[0] = First;
    return result;
   }

  static String fE (String Name, String...Names) {return fe(makeArray(Name, Names));}                                   // Join file name components to make a file with an extension
  static String fN (String Name, String...Names) {return fn(makeArray(Name, Names));}                                   // Join file name components to make a file name
  static String fP (String Name, String...Names) {return fp(makeArray(Name, Names));}                                   // Join file name components to make a file path

  static String fex ( String Path) {return Path.indexOf('.') >= 0 ? Path.replaceFirst("^.*\\.", "") : "";}              // Extract file extension from path
  static String fnex (String Path) {return Path.replaceFirst("^.*/", "");}                                              // Extract file name and extension from path
  static String fnx ( String Path) {return fnex(Path).replaceFirst("\\.[^.]*$", "");}                                   // Extract file name without extension from path
  static String fpnx (String Path) {return Path.replaceFirst("\\.[^.]*$", "");}                                         // Remove extension from file path
  static String fpx ( String Path) {return Path.replaceFirst("/*$", "").replaceFirst("[^/]*$", "");}                    // Extract file path from path

  static class FileNames                                                                                                // File name generator
   {final String folder;                                                                                                // Default folder
    final String file;                                                                                                  // Default file name

    FileNames (String Folder)              {this(Folder, "");}                                                          // Describe a folder in which to create files
    FileNames ()                           {this(pwd(),  "");}                                                          // Create files in this folderDescribe a file name without an extension, variants of which can be made by adding an extension
    FileNames (String Folder, String File) {folder = Folder; file = fnx(File);}                                         // Describe a file name without an extension, variants of which can be made by adding an extension

    FileNames down (String Folder) {return new FileNames(fn(folder, Folder), file);}                                    // Create a set of file names for a sub folder of the original fileset
    FileNames file (String File)   {return new FileNames(           folder,  File);}                                    // Same folder but different default file
    FileNames goUp ()              {return new FileNames(fpx(folder),        file);}                                    // Parent folder

    FileNames blackBoxes ()        {return down("blackboxes");}                                                         // Black boxes folder
    FileNames   includes ()          {return down("includes");}                                                         // Includes folder
    FileNames       logs ()              {return down("logs");}                                                         // Logs folder
    FileNames      tests ()             {return down("tests");}                                                         // Tests folder
    FileNames    verilog ()           {return down("verilog");}                                                         // Verilog folder

    FileNames  traceFile ()           {return file("traceFile");}                                                       // Trace file ready for suffixes

    FileNames minus(FileNames X)                                                                                        // Partial file name from specified point. Useful for specifying included files in programs
     {final String f = folder, F = X.folder;
      if (!f.startsWith(F)) stop("Folder does not start with other folder, folder:", f, "other:", F);
      return new FileNames(f.substring(F.length()).replaceFirst("^/*", ""), file);
     }

    String    c$ () {return fe(folder, file, "c"   );}  String    c () {return fe(file, "c"   );}                       // Long name and short name of file with extension indicated
    String  gds$ () {return fe(folder, file, "gds" );}  String  gds () {return fe(file, "gds" );}
    String  hex$ () {return fe(folder, file, "hex" );}  String  hex () {return fe(file, "hex" );}
    String java$ () {return fe(folder, file, "java");}  String java () {return fe(file, "java");}
    String json$ () {return fe(folder, file, "json");}  String json () {return fe(file, "json");}
    String  lef$ () {return fe(folder, file, "lef" );}  String  lef () {return fe(file, "lef" );}
    String  log$ () {return fe(folder, file, "log" );}  String  log () {return fe(file, "log" );}
    String   md$ () {return fe(folder, file, "md"  );}  String   md () {return fe(file, "md"  );}
    String   pl$ () {return fe(folder, file, "pl"  );}  String   pl () {return fe(file, "pl"  );}
    String   py$ () {return fe(folder, file, "py"  );}  String   py () {return fe(file, "py"  );}
    String  txt$ () {return fe(folder, file, "txt" );}  String  txt () {return fe(file, "txt" );}
    String    v$ () {return fe(folder, file, "v"   );}  String    v () {return fe(file, "v"   );}
    String   ys$ () {return fe(folder, file, "ys"  );}  String   ys () {return fe(file, "ys"  );}
    String    x$ () {return fe(folder, file, "x"   );}  String    x () {return fe(file, "x"   );}

    void    delete_c () {deleteFile(   c$());}
    void delete_java () {deleteFile(java$());}
    void delete_json () {deleteFile(json$());}
    void  delete_lef () {deleteFile( lef$());}
    void  delete_log () {deleteFile( log$());}
    void   delete_md () {deleteFile(  md$());}
    void   delete_pl () {deleteFile(  pl$());}
    void   delete_py () {deleteFile(  py$());}
    void  delete_txt () {deleteFile( txt$());}
    void    delete_v () {deleteFile(   v$());}
    void   delete_ys () {deleteFile(  ys$());}

    String folderWithCwd ()   {return fp(""+Path.of(".").toAbsolutePath().normalize(), folder);}                        // Current working directory
    public String toString () {return "FileNames(folder: "+folder+", file: "+file+")";}
   }

  static String fqn (String Relative) {return Path.of(Relative).toAbsolutePath().normalize().toString();}               // Fully qualified file name from filename relative to current working directory

  class CompressFile
   {final  String sourceFile;
    final  String compressedFile;
           String message;
    int           read = 0;
    CompressFile (String SourceFile, String CompressedFile)
     {final byte[] buffer = new byte[4096 * 4096];
      sourceFile     = SourceFile;
      compressedFile = CompressedFile;

      try
       (final FileInputStream  fis    = new FileInputStream(sourceFile);
        final FileOutputStream fos    = new FileOutputStream(compressedFile);
        final GZIPOutputStream gzipOS = new GZIPOutputStream(fos)
       )
       {int len;
        while ((len = fis.read(buffer)) != -1)
         {gzipOS.write(buffer, 0, len);
          read += len;
         }
        message = "Compressed "+read+" bytes from "+sourceFile+" to "+compressedFile;
       }
      catch (IOException X)
       {stop("Unable to compress file:", sourceFile, "to", compressedFile, X, traceBack(X));
       }
     }
   }

//D1 Timing                                                                                                             // Print log messages

  static class Timer                                                                                                    // Time a section of code
   {final long start = System.nanoTime();                                                                               // Start time
        double end;                                                                                                     // Last request for elapsed time
    public String toString ()
     {return String.format("%6.2f %s", seconds(), camelCaseCaller());
     }
    double seconds () {return end = elapsedTime(start);}                                                                // Seconds since the timer was started
   }

  static Timer timer () {return new Timer();}                                                                           // Create a new timer

  static boolean waitForFileToExist(String FilePath, int TimeOut)                                                       // Wait for a Unix domain socket file to appear, up to a timeout in milliseconds
   {final Path path = Path.of(FilePath);
    final long end = System.currentTimeMillis() + TimeOut;
    while (System.currentTimeMillis() < end)
     {if (fileExists(FilePath)) return true;                                                                            // Socket file exists
      try {Thread.sleep(10);}                                                                                           // Wait briefly before checking again
      catch (InterruptedException E) {Thread.currentThread().interrupt(); return false;}                                // Stop if interrupted
     }
    return fileExists(FilePath);                                                                                        // Check once more at timeout
   }

  static void sleep(double TimeOut)                                                                                     // Sleep for seconds
   {final int t = (int)(TimeOut * 1000);                                                                                // Time is specified in seconds which should be converted to milliseconds
    try {Thread.sleep(t);}                                                                                              // Wait briefly before checking again
    catch (Exception X) {stop("Unable to sleep for specified time in millisecond:", TimeOut, X, traceBack(X));}         // Describe any errors that arose
   }

//D1 Memory                                                                                                             // Print log messages

  static void printMemory(String Title)
   {final long         m = 2<<20;
    final Runtime      r = Runtime.getRuntime();

    final long used      = (r.totalMemory() - r.freeMemory()) / m;
    final long allocated =  r.totalMemory()                   / m;
    final long maximum   =  r.maxMemory()                     / m;
    say(f("%s Used: %d MB, Allocated: %d MB, Maximum: %d MB%n\n", Title, used, allocated, maximum));
   }

//D1 Printing                                                                                                           // Print log messages

  static class StopTest extends RuntimeException                                                                        // Exception used to halt tests
   {private static final long serialVersionUID = 1L;
    StopTest (String Message) {super(Message);}
   }

  static StringBuilder saySb (Object...O)                                                                               // Say something into a string builder
   {final StringBuilder b = new StringBuilder();                                                                        // Print as a series of whitespace separated items
    for (int i = 0; i <  O.length; ++i)
     {final Object o = O[i];
      if (o == null) {b.append("(null)"); continue;}
      final String s = o.toString();

      if (b.length() > 0 && s.length() > 0 && s.charAt(s.length()-1) == '\n')                                           // Print a string that has a new line at the end indicating it is vertically aligned
       {b.append("\n"+s);
       }

      else if (b.length() > 0 && s.length() > 0           &&                                                            // Offset the next item from the previous item with a space unless a space has been provided
        !Character.isWhitespace(b.charAt(b.length() - 1)) &&
        !Character.isWhitespace(s.charAt(0))) b.append(" "+s);
      else b.append(s);
     }
    return  b;
   }

  static void say (Object...O)                                                                                          // Say something
   {final StringBuilder b = saySb(O);                                                                                   // Print as a series of whitespace separated items
    if (b.length() > 0) System.err.println(b.toString());
   }

  static void sayf (String format, Object...O)                                                                          // Say something under the control of a format string
   {System.err.println(String.format(format, O));
    return;
   }

  static void err (Object...O)                                                                                          // Say something and provide an error trace.
   {say(O);
    System.err.println(traceBack());
   }

  static void stop (Object...O)                                                                                         // Say something, provide an error trace and stop
   {final StringBuilder m = saySb(O);                                                                                   // Print as a series of whitespace separated items
    if (stopShouldThrowStopTest) throw new StopTest(""+m);                                                              // Throw rather than stop if so requested
    else
     {if (m.length() > 0) System.err.println(""+m);
      System.err.println(traceBack());
      System.exit(1);
     }
   }

  static void stopNoTrace (Object...O)                                                                                  // Say something and stop
   {final StringBuilder m = saySb(O);                                                                                   // Print as a series of whitespace separated items
    if (stopShouldThrowStopTest) throw new StopTest(""+m);                                                              // Throw rather than stop if so requested
    else
     {if (m.length() > 0) System.err.println(""+m);
      //System.err.println(traceBack());                                                                                // If you cannot find the location of the call of this method uncomment this line
      System.exit(1);
     }
   }

  static interface Stoppable                                                                                            // Intercept a stop request
   {void action();
   }

  static void stopTest (Stoppable Action, String StartsWith)                                                            // Run a test that is expected to stop and, instead,  capture the stop message and test it
   {final boolean s = stopShouldThrowStopTest;
    try
     {stopShouldThrowStopTest = true;
      Action.action();
     }
    catch(StopTest E)
     {final String m = E.getMessage();
      if (ok(m.startsWith(StartsWith))) {} else {stopShouldThrowStopTest = false; say("got:\n", m);}
     }
    finally
     {stopShouldThrowStopTest = s;
     }
   }

//D1 Testing                                                                                                            // Test expected output against got output

  static boolean runTest (int TestNumber)                                                                               // Whether to run the indicated test group
   {final String n = mainArg(runTest);                                                                                  // Whether the  number of the test to be executed was specified
    runTestCurrent = TestNumber;                                                                                        // Current test number
    return n == null || n.equals(""+TestNumber);                                                                        // Execute all tests or a specific test
   }

  static boolean ok (boolean b)                                                                                         // Check test results match expected results.
   {if (b) {++testsPassed; return true;}
    testsFailed++;
    err(testName(), "failed");
    return false;
   }

  static boolean ok (Object a, Object b)                                                                                // Check test results match expected results.
   {if (a.toString().equals(b.toString())) {++testsPassed; return true;}
    final boolean n = b.toString().contains("\n");
    testsFailed++;
    if (n) err(testName(), "Failed, got:\n"+a+"\n");
    else   err(a, "\ndoes not equal\n", b, "\nin", testName());
    return false;
   }

  static boolean ok (String got, String expected, int Margin)                                                           // Confirm two strings match beyond the margin or show the first line of differences
   {final String        G = got, E = expected;
    final int          lg = G.length(), le = E.length();
    final StringBuilder b = new StringBuilder();

    boolean matchesLen = true, matches = true;
    if (le != lg)                                                                                                       // Failed on length
     {matchesLen = false;

      int X = 0;
      final int N = min(le, lg);
      for (int i = 0; i < N; i++)                                                                                       // Check each character side by side
       {final char g = G.charAt(i);
        final char e = E.charAt(i);
        if (e != g) ++X;
       }
      if (X == 0)
       {say(b, testName(), "Failed: mismatched length, got", lg, "expected", le, "but first", N, "characters do match");
       }
     }

    int l = 1, c = 0;                                                                                                   // Line and character of first failure
    final int N = min(le, lg);                                                                                          // Print to the end of the shortest string
    for (int i = 0; i < N && matches; i++)                                                                              // Check each character in the overlapping area of the got and expected strings
     {final int e = E.charAt(i), g = G.charAt(i);                                                                       // Each character of the overlap
      if (c >= Margin && e != g)                                                                                        // Character mismatch beyond margin between got and expected so print entire string highlighting the differences in the first line that differs
       {final String ee = e == '\n' ? "new-line" : ""+(char)e;                                                          // Handle new lines gracefully
        final String gg = g == '\n' ? "new-line" : ""+(char)g;
        final String ruler = "0----+----1----+----2----+----3----+----4----+----5----+----6----+----7----+----8----+----9----+----";
        final String error = "Line: "+l+" character: "+c+                                                               // Location of error
         ", expected="+ee+"= got="+gg+"=";

        say(b, error); //say(b, ruler);

        final String[]sg = G.split("\\n");                                                                              // Got as lines
        final String[]se = E.split("\\n");                                                                              // Expected as lines
        for(int k = 0; k < min(se.length, sg.length); k++)                                                              // Show each line in the string
         {if (l == k+1)                                                                                                 // Write the difference line for the first line with errors
           {final String Eg = sg[k], Ee = se[k];                                                                        // Differing versions of first line with errors in it
            final StringBuilder dg = new StringBuilder();                                                               // The difference on got
            final StringBuilder de = new StringBuilder();                                                               // The difference on expected
            final StringBuilder dm = new StringBuilder();                                                               // The difference markers
            final int n = min(Eg.length(), Ee.length());                                                                // Overlaps between expected and got on first differing line
            if (n > 0)                                                                                                  // Overlap exists
             {for(int j = 0; j < n; j++)                                                                                // Show each line in the string
               {final char cg = Eg.charAt(j), ce = Ee.charAt(j);                                                        // Characters at current position
                dg.append(cg == ce ? ' ' : cg);                                                                         // Difference line for got
                de.append(cg == ce ? ' ' : ce);                                                                         // Difference line for expected
                dm.append(cg == ce ? ' ' : '^');                                                                        // Difference markers
               }
              final String r = ruler.repeat(1 + n / 100);                                                               // A sufficiently long ruler to bracket the difference lines
              say(b, r);                                                                                                // Write the difference lines bracketed with rulers
              say(b, sg[k]);                                                                                            // What we got
            //say(b, dg);
              say(b, de); say(b, dm);                                                                                   // Difference markers
            //say(b, error); say(b, r);                                                                                 // Error detail
             }
           }
          else say(b, sg[k]);                                                                                           // Line that is not the first error line
         }
        matches = false;
       }
      if (e == '\n') {++l; c = 0;} else c++;
     }

    final boolean pass = matchesLen && matches;
    if (pass) ++testsPassed; else {++testsFailed; err(b);}                                                              // Show error location with a trace back so we know where the failure occurred
    return pass;
   }

  static boolean ok (String got, String expected)                                                                       // Confirm two strings match or show the first line of differences
   {return ok(got, expected, 0);
   }

  static boolean ok (int margin, String got, String expected)                                                           // Confirm two strings
   {final String G = differentiateLines(margin, got),
                 E = differentiateLines(margin, expected);
    return ok(G, E, margin);
   }

  static boolean ok (Integer G, Integer E)                                                                              // Check that two integers are equal
   {if (false)                        {                                                             return true ;}
    else if ( G == null && E == null) {                                              ++testsPassed; return true ;}
    else if ( G != null && E == null) {err(String.format("Expected null, got:", G)); ++testsFailed; return false;}
    else if ( G == null && E != null) {err(String.format("Got null, expected:", E)); ++testsFailed; return false;}
    else if (!G.equals(E))            {err(testName(), G, "!=", E);           ++testsFailed; return false;}
    else                              {                                              ++testsPassed; return true ;}
   }

  static boolean ok (Long    G, Long    E)                                                                              // Check that two longs are equal
   {if (false)                        {return false;}
    else if ( G == null && E == null) {                                              ++testsPassed; return true ;}
    else if ( G != null && E == null) {err(String.format("Expected null, got:", G)); ++testsFailed; return false;}
    else if ( G == null && E != null) {err(String.format("Got null, expected:", E)); ++testsFailed; return false;}
    else if (!G.equals(E))            {err(testName(), G, "!=", E);           ++testsFailed; return false;}
    else                              {                                              ++testsPassed; return false;}
   }

  static boolean ok (Integer[]G, String E)                                                                              // Check that two integer arrays are are equal
   {return ok(""+G, E);
   }

  static boolean ok (Integer[]G, Integer[]E)                                                                            // Check that two integer arrays are are equal
   {final StringBuilder b = new StringBuilder();
    final int lg = G.length, le = E.length;

    if (le != lg)
     {err(testName(), "Failed:",
       "mismatched length, got", lg, "expected", le, "got:\n"+G);
      ++testsFailed;
      return false;
     }

    int fails = 0, passes = 0;
    for (int i = 1; i <= lg; i++)
     {final Integer e = E[i-1], g = G[i-1];
      if (false)                       {}
      else if (e == null && g == null) {}
      else if (e != null && g == null) {b.append(String.format("Index %d expected %d, but got null\n", i, e   )); ++fails;}
      else if (e == null && g != null) {b.append(String.format("Index %d expected null, but got %d\n", i, g   )); ++fails;}
      else if (!e.equals(g))           {b.append(String.format("Index %d expected %d, but got %d\n",   i, e, g)); ++fails;}
      else ++passes;
     }
    if (fails > 0) err(b);
    testsPassed += passes; testsFailed += fails;                                                                        // Passes and fails
    return fails > 0;
   }

  static boolean ok (int[]G, int[]E)                                                                                    // Check that two integer arrays are are equal
   {final Integer[]g = new Integer[G.length];
    final Integer[]e = new Integer[E.length];
    for (int i = 0; i < G.length; i++) g[i] = G[i];
    for (int i = 0; i < E.length; i++) e[i] = E[i];
    return ok(g, e);
   }

  static boolean ok (Stack<String>G, Stack<String>E)                                                                    // Check that two stacks of strings are equal
   {return ok(joinLines(G), joinLines(E));
   }

  static void testSummary ()                                                                                            // Print a summary of the testing
   {final double d = elapsedTime(start);                                                                                // Run time in seconds
    final String
      a = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss")),                                              // Time at which run was executed
      C = Thread.currentThread().getStackTrace()[2].getClassName(),                                                     // Containing class
      c = C.substring(C.lastIndexOf('.') + 1),                                                                          // Short name of containing class
      m = String.format("tests in %7.4f seconds using %s at %s", d, c, a);                                              // Format test summary
    if (false) {}                                                                                                       // Analyze results of tests
    else if (testsPassed == 0 && testsFailed == 0) say("No",    m);                                                     // No tests
    else if (testsFailed == 0)   say("PASSed ALL", testsPassed, m);                                                     // Passed all tests
    else say("Passed "+testsPassed+",    FAILed:", testsFailed, m);                                                     // Failed some tests
    //System.exit(testsFailed > 0 ? 1 : 0);                                                                             // Set the return code
   }

//D1 Command Execution                                                                                                  // Execute a command sequence and return its stdout and stderr

  static String pwd () {return System.getProperty("user.dir");}                                                         // Current working folder
  static long   pid () {return ProcessHandle.current().pid();}                                                          // Pid of current process

  static class ExecCommand                                                                                              // Execute a command sequence
   {final String command;
    final String     out;                                                                                               // Normal output
    final String     err;                                                                                               // Error output
    final Timer    timer = new Timer();                                                                                 // Time taken to execute command in seconds
    final int  exitCode;

    ExecCommand (String Command)
     {command = Command;
      final StringBuilder O = new StringBuilder();                                                                      // Standard output
      final StringBuilder E = new StringBuilder();                                                                      // Standard input
      int                rc = 0;                                                                                        // Return code from command

      try
       {final ProcessBuilder b = new ProcessBuilder("bash", "-c", command);
        final Process        p = b.start();

        final Thread o = new Thread(() ->
         {try (final BufferedReader reader = new BufferedReader(new InputStreamReader(p.getInputStream())))
           {String line; while ((line = reader.readLine()) != null) O.append(line).append(System.lineSeparator());
           }
          catch (IOException E1) {stop("Unable to read standard command output:", E1, traceBack(E1));}
         }); o.start();

        final Thread e = new Thread(() ->
         {try (final BufferedReader reader = new BufferedReader(new InputStreamReader(p.getErrorStream())))
           {String line; while ((line = reader.readLine()) != null) E.append(line).append(System.lineSeparator());
           }
          catch (IOException E2) {stop("Unable to read error command output:", E2, traceBack(E2));}
         }); e.start();

        rc = p.waitFor();

        o.join(); e.join();
       }
      catch (Exception E3) {stop("Unable to execute command:", command, E3, traceBack(E3));}
      out = ""+O; err = ""+E; exitCode = rc;                                                                            // Results of command execution
      if (rc != 0) stop(this);
     }

    ExecCommand (StringBuilder Command) {this(""+Command);}

    public String toString()                                                                                            // Print execution results
     {final StringBuilder s = new StringBuilder();
      s.append(f("Command: %s\n", command ));
      s.append(f("code   : %d\n", exitCode));
      s.append(f("stdout : %s\n", out     ));
      s.append(f("stderr : %s\n", err     ));
      s.append(f("time   : %7.2f seconds\n", timer.seconds()));
      if (exitCode == 124) s.append("Timed out\n");
      return ""+s;
     }
   }

  static String currentCommandLine () {return ProcessHandle.current().info().commandLine().get();}                      // The command use to launch the current process

  static String mainArg(String Arg)                                                                                     // Retrieve a command line argument by prefix
   {if (mainArguments == null) stop("No command line arguments recorded - did you set mainArguments?");                 // Complain if no arguments were recorded by the main program entry point
    for (int i = mainArguments.length; i > 0; --i)                                                                      // Arguments in reverse
     {final String a = mainArguments[i-1];                                                                              // Each argument
      if (a.regionMatches(true, 0, Arg, 0, Arg.length())) return a.substring(Arg.length());                             // Look for the last argument matching the supplied prefix. This allow subsequent calls to conveniently add overriding parameters at the end
     }
    return null;
   }

  static void startCopies(int N, String Indicator, String...Parameters)                                                 // Start N copies of the current program. Each started copy is given a unique command line keyword value to separate it.  If running inside a test the test number is also supplied to avoid running all the other tests as well as the current
   {final String c = currentCommandLine();
    final StringBuilder s = new StringBuilder(); for (String p: Parameters) s.append(" "+p);
    if (runTestCurrent > 0) s.append(" "+runTest+runTestCurrent);

    try
     {for(int i = 0; i < N; ++i)
       {final String C = f("%s %s%d%s", c, Indicator, i, ""+s);
        new ProcessBuilder("sh", "-c", C)
         .redirectOutput(ProcessBuilder.Redirect.INHERIT)
         .redirectError (ProcessBuilder.Redirect.INHERIT)
         .start();
       }
     }
    catch(Exception E) {stop("Unable to start a copy of the current program:", E, traceBack(E));}
   }

//D1 Unix domain sockets                                                                                                // Run a unix domain socket server using messages with a Java integer message prefix specifying the length of the message. The server only has one client. The server shuts down when the sole client requests termination.  Otherwise messages are exchanged on the one client channel opened until the client requests shut down by sending an empty message.

  static class UnixDomainServer                                                                                         // Unix domain server that has only one client per server
   {final static String  serverKeyWord = "server=";                                                                     // The keyword used to indicate that we on the server
    final static String    areaKeyWord = "area=";                                                                       // The keyword used to associate a caller supplied number with the server
    final static String  launchKeyWord = "launch=";                                                                     // The keyword used to indicate the position of the server in multi server launch
    final static String      socketDir = "/tmp/udxs";                                                                   // Directory of sockets for client to servers communications
    final String            socketPath;                                                                                 // The socket file we are going to communicate over
    final boolean             onServer;                                                                                 // Whether we are on the server
    final boolean             onClient;                                                                                 // Whether we are on the client
    final SocketChannel         socket;                                                                                 // Client socket
    final int                     area;                                                                                 // A number supplied by the caller to identify the sever

    UnixDomainServer (int Area)                                                                                         // Run a unix domain server that accepts integer messages from a single client, processes them and return the results to the client.  Messages are encoded as an integer giving the total message length followed by the bytes of the message. The area parameter supplies  a unique number to each server started
     {final String server = mainArg(serverKeyWord);                                                                     // Server socket file name
      area = Area; onServer = server != null; onClient = !onServer;                                                     // Whether we are on the server or the client
      socketPath = onServer ? server : fe(socketDir, ""+UUID.randomUUID(), "sock");                                     // Choose a socket name or use the one supplied

      if (onServer)                                                                                                     // Run server
       {try
        (ServerSocketChannel s = openServerUnixDomainSocket();                                                          // Open server socket and bind to named path
               SocketChannel c = s.accept())                                                                            // Accept a connection request from a client
         {for(int l = 0;; ++l)                                                                                          // Process messages from the client
           {final ByteBuffer i = readMessageFromSocket(c);                                                              // Read message from client
            if (i.remaining() > 0)                                                                                      // Finished on a zero length message
             {writeMessageToSocket(c, processMessage(i));                                                               // Process message and obtain a resulting message to send back
             }
            else
             {writeMessageToSocket(c, null);                                                                            // Send an empty message back in response to a close request
              System.exit(0);                                                                                           // Close the server down
             }
           }
         }
        catch (Exception E) {stop("Unix domain socket read error:", E, traceBack(E));}                                  // Something went badly wrong with the server
        socket = null;                                                                                                  // There is no client socket on the server
       }
      else
       {startCopies(1, launchKeyWord, areaKeyWord+area, serverKeyWord+socketPath);                                      // Start the server from the client
        socket = openClientUnixDomainSocket();                                                                          // Open socket retrying if necessary
       }
     }
    UnixDomainServer () {this(0);}                                                                                      //Assume that the is only one server and give it a default identifying number

    class SocketAndPath                                                                                                 // Socket and path that has been opened
     {final SocketChannel socket;
      final String path;
      SocketAndPath (SocketChannel Socket)                                                                              // Save the latest client socket details
       {socket = Socket; path = socketPath; clientSocketsOpened.push(this);
       }
     }

    ByteBuffer processMessage (ByteBuffer Message)                                                                      // Process a message sent to the server on the server and send the processing results from the server back to the client
     {final ByteBuffer b = ByteBuffer.allocate(Integer.BYTES);                                                          // Sample output message
      b.putInt(42);                                                                                                     // Load message
      b.flip();                                                                                                         // Make the buffer ready for sending
      return b;                                                                                                         // Return the resulting message
     }

    static ByteBuffer readMessageFromSocket (SocketChannel Socket)                                                      // Read a message whose entire length is expressed in an integer at the start of a message
     {final int H = Integer.BYTES;                                                                                      // Header size
      final int L = 256;                                                                                                // Maximum message size in bytes including header
      try
       {final ByteBuffer h = ByteBuffer.allocate(H);                                                                    // Allocate buffer for h

        while (h.hasRemaining())
         {final int r = Socket.read(h);                                                                                 // Read header
          //if (r <= 0) stop("Invalid message", currentCommandLine());
          if (r <= 0) System.exit(0);                                                                                   // To avoid being flooded with termination messages when a process encounters an error
         }

        h.flip();                                                                                                       // Read from buffer
        final int size = h.getInt();                                                                                    // Get size of message
        if (size < H) stop("m payload length is negative:", size);                                                      // Check size is long enough for there to be a body to the message
        if (size > L) stop("m longer than maximum limit. m size is:", size, "limit is:", L);                            // Check size is long enough for there to be a body to the message

        final ByteBuffer message = ByteBuffer.allocate(size-H);                                                         // Space for the reminder of the message

        if (size > H) while (message.hasRemaining()) if (Socket.read(message) <= 0) stop("Message too short");          // Read message

        message.flip();                                                                                                 // Make buffer readable
        return message;                                                                                                 // Return message in a buffer
       }
      catch (Exception E) {stop("Unix domain socket read error:", E, traceBack(E));}                                    // Something went badly wrong with the message read
      return null;
     }

    static void writeMessageToSocket (SocketChannel Socket, ByteBuffer Message)                                         // Write a message preceded by its entire length
     {final ByteBuffer m = Message;                                                                                     // Message, which may be null if no message is being supplied
      final int        H = Integer.BYTES;                                                                               // Size of header
      try
       {final ByteBuffer h = ByteBuffer.allocate(H);                                                                    // Allocate buffer for header
        h.putInt((m != null ? m.remaining() : 0) + H);                                                                  // Set total message size
        h.flip();                                                                                                       // Make header readable

        while (h.hasRemaining())  if (Socket.write(h)  <= 0) stop("Invalid message header write");                      // Write header  in as many steps as are needed
        if (m != null) while (m.hasRemaining()) if (Socket.write(Message) <= 0) stop("Message write failed");           // Write message in as many steps as are needed
       }
      catch (Exception E) {stop("Unix domain socket write error:", E, traceBack(E));}                                   // Something went badly wrong with the message write
     }

    static ByteBuffer writeMessageToSocketAndReadResponse (SocketChannel Socket, ByteBuffer Message)                    // Write a message to the server, wait for the response and return it
     {        writeMessageToSocket(Socket, Message);
      return readMessageFromSocket(Socket);
     }

    ByteBuffer writeMessageToSocketAndReadResponse(ByteBuffer Message)                                                  // Write a message to the server, wait for the response and return it
     {return writeMessageToSocketAndReadResponse(socket, Message);                                                      // Return response
     }

    ServerSocketChannel openServerUnixDomainSocket ()                                                                   // Open a server Unix domain socket
     {deleteFile(socketPath);
      try
       {ServerSocketChannel socket = ServerSocketChannel.open(StandardProtocolFamily.UNIX);                             // Open Unix domain socket

        try
         {makePath(fpx(socketPath));
          socket.bind(UnixDomainSocketAddress.of(socketPath));
          return socket;
         }
        catch (Exception E) {socket.close(); stop("Unix domain socket bind error:", socketPath, E, traceBack(E));}      // Something went badly wrong with the socket bind
       }
      catch (Exception E) {stop("Unix domain socket server open error:", E, traceBack(E));}                             // Something went badly wrong with the socket creation
      return null;
     }

    SocketChannel openClientUnixDomainSocket ()                                                                         // Open a client Unix domain socket
     {for(int i = 0; i < socketOpenRetries; ++i)
       {try
         {final SocketChannel socket = SocketChannel.open(StandardProtocolFamily.UNIX);                                 // Open Unix domain socket
          socket.connect(UnixDomainSocketAddress.of(socketPath));
          new SocketAndPath(socket);                                                                                    // Record the details of the client socket being opened
          return socket;
         }
        catch (Exception E)
         {try {if (socket != null) socket.close();}
          catch (IOException X) {stop("Unable to close socket on path:", socketPath, X, traceBack(X));}
         }
        sleep(socketOpenRetryWait);
       }
      stop("Unable to open socket on path:", socketPath);                                                               //Unable to open the socket even after multiple tries
      return null;
     }

    static void closeClientUnixDomainSockets ()                                                                         // Close all the opened sockets and their attached servers by sending them an empty message
     {for (SocketAndPath s : clientSocketsOpened)
       {writeMessageToSocketAndReadResponse(s.socket, null);                                                            // Request closure
        try {s.socket.close();}                                                                                         // Close socket
        catch (Exception E) {stop("Unable to close unix domain socket:", s.path, E, traceBack(E));}                     // Something went badly wrong
        deleteFile(s.path);                                                                                             // Remove socket file
       }
     }
   }

  static String dumpByteBuffer (ByteBuffer B)                                                                           // Dump a byte buffer
   {final StringBuilder s = new StringBuilder(f("capacity=%d position=%d limit=%d%n", B.capacity(), B.position(), B.limit()));
    final int N = min(16, B.limit());
    for (int i = 0; i < N; i++) s.append(f("%4d: %3d%n", i, B.get(i) & 0xFF));
    return ""+s;
   }

  static boolean onServer ()         {return mainArguments != null && mainArg("server=") != null;}                      // On server
  static int       inArea ()         {return Integer.parseInt(mainArg("area="));}                                       // Memory area controlled by server
  static boolean   inArea (int Area) {return onServer() && inArea() == Area;}                                           // On server and controlling the specified area of memory

//D1 Tests                                                                                                              // Tests

  static String testCallerName (int Level) {return Level > 0 ?  testCallerName(Level-1) : traceTest();}                 // Has to go before the start of tests

  void testsStartHere ()                                                                                                // Line number in the current file where tests start - so many calls made from this point onwards should be assumed to be part of the test harness rather than the code to be tested
   {final StackTraceElement[] t = Thread.currentThread().getStackTrace();
    for(int i = t.length-1; i >= 0; --i)
     {final StackTraceElement s = t[i];
      if (s.getMethodName().equals("testsStartHere"))
       {testsStartHere.put(s.getFileName(), s.getLineNumber());
        return;
       }
     }
    stop("Unable to locate where tests start");
   }

  static void test_log_two()
   {ok(logTwo(0), 0);
    ok(logTwo(1), 0);
    ok(logTwo(2), 1);
    ok(logTwo(3), 2);
    ok(logTwo(4), 2);
    ok(logTwo(5), 3);
    ok(logTwo(6), 3);
    ok(logTwo(7), 3);
    ok(logTwo(8), 3);
    ok(logTwo(9), 4);
   }

  static void test_power_two()
   {ok(nextPowerOfTwo(0),  1);
    ok(nextPowerOfTwo(1),  1); ok(prevPowerOfTwo( 1), 1);
    ok(nextPowerOfTwo(2),  2); ok(prevPowerOfTwo( 2), 2);
    ok(nextPowerOfTwo(3),  4); ok(prevPowerOfTwo( 3), 2);
    ok(nextPowerOfTwo(4),  4); ok(prevPowerOfTwo( 4), 4);
    ok(nextPowerOfTwo(5),  8); ok(prevPowerOfTwo( 5), 4);
    ok(nextPowerOfTwo(6),  8); ok(prevPowerOfTwo( 6), 4);
    ok(nextPowerOfTwo(7),  8); ok(prevPowerOfTwo( 7), 4);
    ok(nextPowerOfTwo(8),  8); ok(prevPowerOfTwo( 8), 8);
    ok(nextPowerOfTwo(9), 16); ok(prevPowerOfTwo( 9), 8);
   }

  static void test_max_min()
   {ok(min(3,  2,  1),  1);
    ok(max(1,  2,  3),  3);
    ok(min(3d, 2d, 1d), 1d);
    ok(max(1d, 2d, 3d), 3d);
    ok(maxInt(null, null, 1),    1);
    ok(minInt(null, 2, null, 3), 2);
   }

  static void test_longest_line()
   {ok(longestLine(""),      0);
    ok(longestLine("A"),     1);
    ok(longestLine("\n"),    1);
    ok(longestLine("\n\n"),  1);
    ok(longestLine("\nA\n"), 2);
    ok(longestLine("A\nBBB\nCC\n"), 4);
    ok(nws(" a \n\n\n b \n\n\n"), """
 a
 b
""");
   }

  static void test_files()
   {final String p = "/tmp/z/z/"+pid()+"/", a = p+"aaa.txt", b = p+"bbb.txt";
    final StringBuilder s = new StringBuilder();
    s.append("Hello\nWorld");
    writeFile(a, s);
    writeFile(b, s);
    ok(readFile(a),  "[Hello, World]");
    final Stack<Path> f = findFiles(p);
    ok(findFiles(p), "["+p+"aaa.txt, "+p+"bbb.txt]");

    stopTest(()->deleteAllFiles(p, 1), "Delete request would delete 2 files, which is more than the specified limit of: 1");

    ok(findFiles(p), "["+p+"aaa.txt, "+p+"bbb.txt]");
    deleteAllFiles(p, 2);
    ok(findFiles(p), "[]");
    ok(!folderExists(p));
    ok(fileName(a), "aaa.txt");
    ok(fileExt(a), "txt");
    ok(folderName(a), p);
   }

  static void test_join_stack()
   {final Stack<String> s = new Stack<>();
    ok(joinStrings(s, ","), "");
    s.push("a");
    ok(joinStrings(s, ","), "a");
    s.push("b");
    ok(joinStrings(s, ","), "a,b");
   }

  static void test_join_set()
   {final TreeSet<String> s = new TreeSet<>();
    ok(joinStrings(s, ","), "");
    s.add("a");
    ok(joinStrings(s, ","), "a");
    s.add("b");
    ok(joinStrings(s, ","), "a,b");
   }

  static void test_command()
   {final ExecCommand e = new ExecCommand("echo AAAA && echo BBBB 1>&2");
    ok(e.out, """
AAAA
""");
    ok(e.err, """
BBBB
""");
    ok(e.exitCode, 0);
   }

  static void test_differentiate_lines()
   {say(differentiateLines(4, """
 1  AAAAAAAA
 2  BBBBAAAA
 3  CCCCAAAA
 4  CCCCAAAA
 5  DDDDAAAA
"""));
   }

  static void test_properties()
   {final String f = "/tmp/z.txt";
    final TreeMap<String,String> p = new TreeMap<>();
    p.put("A", "a");
    p.put("B", "b");
    p.put("C", "c");
    writeProperties(f, p);
    final Stack<String> s = readFile(f);
    final TreeMap<String,String> q = readProperties(f);
    ok(s, "[A=a, B=b, C=c]");
    ok(q, "{A=a, B=b, C=c}");
   }

  static void test_ifs()
   {ok(ifs("22"), 22);
   }

  static void test_md5()
   {ok(md5Sum("Hello World"), "b10a8db164e0754105b7a99be72e3fe5");
    final int[]a = {1,2,3};
    //stop(md5Sum(a));
    ok(md5Sum(a), "202cb962ac59075b964b07152d234b70");
   }

  static void test_fileNames()
   {ok(fe  ("/home/phil", "a", "b", "c"), "/home/phil/a/b.c");
    ok(fn  ("/home/phil", "a", "b.c"),    "/home/phil/a/b.c");
    ok(fp  ("/home/phil", "a", "b", "c"), "/home/phil/a/b/c/");
    ok(fex ("/home/phil/a/b.c"),          "c");
    ok(fnx ("/home/phil/a/b.c"),          "b");
    ok(fnex("/home/phil/a/b.c"),          "b.c");
    ok(fpx ("/home/phil/a/b.c"),          "/home/phil/a/");
    ok(fpnx("/home/phil/a/b.c"),          "/home/phil/a/b");

    final FileNames f = new FileNames("aaa", testName());
    ok(f.pl$(), "aaa/fileNames.pl");
    ok(f.pl(),      "fileNames.pl");

    final FileNames d = f.down("includes");
    ok(d.pl$(), "aaa/includes/fileNames.pl");
    ok(d.pl(),               "fileNames.pl");

    final FileNames s = d.file("bbb");
    ok(s.pl$(), "aaa/includes/bbb.pl");
    ok(s.pl(),               "bbb.pl");

    final FileNames u = s.goUp();
    ok(u.pl$(), "aaa/bbb.pl");
    ok(u.pl(),      "bbb.pl");

    final FileNames x = s.minus(u);
    ok(x.pl$(), "includes/bbb.pl");
    ok(x.pl(),           "bbb.pl");
    ok(x.x$(),  "includes/bbb.x");
    ok(x.x(),            "bbb.x");
   }

  static void test_replaceAll()
   {final StringBuilder s = new StringBuilder();
    s.append("""
a   aa    aaa
bb  bbb   bbbb
a   aa    aaa
""");
    replaceAll(s, "aaa", "AAA");
    ok(s, """
a   aa    AAA
bb  bbb   bbbb
a   aa    AAA
""");
   }

  static void test_modZero()
   {ok(modZero(0, 4), 0);
    ok(modZero(1, 4), 4);
    ok(modZero(2, 4), 4);
    ok(modZero(3, 4), 4);
    ok(modZero(4, 4), 4);
    ok(modZero(5, 4), 8);
   }

  static void test_hextoInt()
   {ok(hexToInt("axxx"),  10);
    ok(hexToInt("x1zbx"), 27);
    ok(decToInt("1x1xx"), 11);
   }

  static void test_formatComments()
   {final String s = """
a # Aaaa

b                                                                                                                                 // Bbbb
cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc // Cccc
// Ddddd
  array_pcConstant array_pcConstant_rom (.address(pc), .data(arrayData_pcConstant)); // Connect to module providing array

""";
    ok(formatComments(s), """
a                                                                                                                       # Aaaa

b                                                                                                                       // Bbbb
cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc // Cccc
// Ddddd
  array_pcConstant array_pcConstant_rom (.address(pc), .data(arrayData_pcConstant));                                    // Connect to module providing array
""");
   }

  static void test_callerName()
   {ok(callerName(), "test_callerName");
    class Caller
     {final String name = callerName();
      Caller()
       {ok(callerName(), "test_callerName");
       }
     }
    final Caller c = new Caller();
    ok(c.name, "test_callerName");
    new Test().testsStartHere();
    //stop(testCallerName(3));
    ok(testCallerName(3).matches("""
Test.java:.*?:traceTest
Test.java:.*?:testCallerName
Test.java:.*?:testCallerName
Test.java:.*?:testCallerName
Test.java:.*?:testCallerName
"""));
   }

  static void test_trimRightAndPad()
   {final String    S = "A   ";
    ok(trimRightAndPad(S, 2), "A ");
    ok(trimRightAndPad(S, 3), "A  ");
    final StringBuilder s = new StringBuilder("A   ");
    trimRightAndPad(s, 2); ok(""+s, "A ");
    trimRightAndPad(s, 3); ok(""+s, "A  ");
   }

  static void test_roundUp()
   {ok(roundUp(5, 3), 6);
    ok(roundUp(6, 3), 6);
    ok(roundUp(7, 3), 9);
   }

  static void test_startCopies()                                                                                        // Test separately from the command line: timeout 1m perl -M"MakeWithPerl" -e"MakeWithPerl::makeWithPerl" -I/home/phil/perl/cpan/MakeWithPerl/lib -- --run  "/home/phil/btreeList/Test.java" --javaHome "/home/phil/btreeList" startCopies
   {final String key = UnixDomainServer.serverKeyWord;
    if (mainArg(key) == null && mainArg("startCopies") != null) startCopies(2, key);                                    // Only run if the enabling keyword is present and the suppressing keyword is not
   }

  static void test_unixDomainServer()
   {final UnixDomainServer u = new UnixDomainServer()                                                                   // Server
     {ByteBuffer processMessage(ByteBuffer Message)                                                                     // Process a message received by the server
       {final int        N = Message.getInt();                                                                          // Get message content
        final ByteBuffer b = ByteBuffer.allocate(Integer.BYTES);                                                        // Allocate result buffer
        b.putInt(N<<1);                                                                                                 // Outgoing message
        b.flip();                                                                                                       // Make the buffer ready for sending
        return b;                                                                                                       // Send result
       }
     };

    if (u.onClient)                                                                                                     // Client
     {for(int i = 0, N = 9; i < N; ++i)
       {final ByteBuffer b = ByteBuffer.allocate(Integer.BYTES);
                         b.putInt(i);
                         b.flip();
        final ByteBuffer r = u.writeMessageToSocketAndReadResponse(b);
        ok(r.getInt(), i<<1);
       }
      UnixDomainServer.closeClientUnixDomainSockets();
      ok(fileExists(u.socketPath), false);                                                                              // Confirm socket file has been removed
     }
   }

  static void oldTests()                                                                                                // Tests thought to be in good shape
   {test_log_two();
    test_power_two();
    test_max_min();
    test_longest_line();
    test_files();
    test_join_stack();
    test_join_set();
    test_command();
   //test_string();
    test_properties();
    test_ifs();
    test_md5();
    test_fileNames();
    test_modZero();
    test_hextoInt();
    test_formatComments();
    test_callerName();
    test_trimRightAndPad();
    test_roundUp();
    test_startCopies();
    test_unixDomainServer();
   }

  static void newTests()                                                                                                // Tests being worked on
   {oldTests();
   }

  public static void main(String[] args)                                                                                // Test if called as a program
   {mainArguments = args;                                                                                               // Test groups if supplied
    try                                                                                                                 // Get a traceback in a format clickable in Geany if something goes wrong to speed up debugging.
     {if (github_action) oldTests(); else newTests();                                                                   // Tests to run
      testSummary();                                                                                                    // Summarize test results
      System.exit(testsFailed);
     }
    catch(Exception e)                                                                                                  // Get a traceback in a format clickable in Geany
     {System.err.println(e);
      System.err.println(fullTraceBack(e));
      System.exit(1);
     }
   }
 }
