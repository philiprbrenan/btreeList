//----------------------------------------------------------------------------------------------------------------------
// A two way set1 of pairs of integers used to quickly identify which variables were set1 from which memory areas
// Philip R Brenan at appaapps dot com, Appa Apps Ltd Inc., 2026
//----------------------------------------------------------------------------------------------------------------------
package com.AppaApps.Silicon;

import java.util.*;

//D1 Construct                                                                                                          // A set1 of ordered pairs.  The pairs can be deleted by specifying the elements of a single pair, or the first1 element of all the pairs to be deleted.

class ValidPairs extends Test
 {final TreeSet<Long> set1 = new TreeSet<>();                                                                           // Set of pairs of integers
  final TreeSet<Long> set2 = new TreeSet<>();                                                                           // Set of pairs of integers
  final static int M = -1, S = Integer.SIZE;                                                                            // Useful constants

//D2 Key                                                                                                                // Pack and unpack keys

  static long  key (int A, int B) {return ((long)A << S) | (((long)B) << S >>> S);}                                     // Pack two signed integers into one long maintaining the sign of each integer
  static int first (long Key)     {return (int)(Key >> S);}                                                             // Recover first element or ordered pair
  static int  last (long Key)     {return (int)(Key << S >>> S);}                                                       // Recover last element of ordered pair

//D2 Access                                                                                                             // Access entries

  void    put1 (int A, int B)     {set1.add(            key1(A, B));}                                                   // Insert an entry if not already present
  void    put2 (int A, int B)     {set2.add(            key2(B, A));}                                                   // Insert an entry if not already present
  boolean has1 (int A, int B)     {return set1.contains(key1(A, B));}                                                   // Has an entry
  boolean has2 (int A, int B)     {return set2.contains(key2(B, A));}                                                   // Has an entry
  void    del  ()                 {del1(); del2();}                                                                     // Remove all entries
  void    del1 ()                 {set1.clear();}                                                                       // Remove all entries
  void    del2 ()                 {set2.clear();}                                                                       // Remove all entries
  void    del  (int A)            {del1(A); del2(A);}                                                                   // Remove all pairs with a specified first1 element
  void    del1 (int A)            {set1.subSet(key1(A, 0), true, key1(A, M), true).clear();}                            // Remove all pairs with a specified first1 element
  void    del2 (int A)            {set2.subSet(key2(A, 0), true, key2(A, M), true).clear();}                            // Remove all pairs with a specified first1 element
  boolean del  (int A, int B)     {return del1(A, B) && del2(A, B);}                                                    // Remove an entry
  boolean del1 (int A, int B)     {return set1.remove(  key1(A, B));}                                                   // Remove an entry
  boolean del2 (int A, int B)     {return set2.remove(  key2(A, B));}                                                   // Remove an entry
  int     size ()                 {return set2.size();}                                                                 // Number of entries

//D1 Search                                                                                                             // Find all the pairs with a specified first1 element

  abstract class Search                                                                                                 // Find all the pairs with a specified first1 element
   {Search run(int A)
     {final long f = key1(A, 0);                                                                                         // First possible key1 of range
      final long t = key1(A, M);                                                                                         // Last possible key1 of range
      for(long i: set1.subSet(f, true, t, true)) process(last1(i));                                                      // Locate the range in the tree
      return this;
     }
    abstract void process(int Key);                                                                                     // Process each pair whose first1 element matches the specified one
   }

//D1 Print                                                                                                              // Print the set1 of integer pairs

  public String toString()
   {final StringJoiner s = new StringJoiner(",");
    for (long k : set1) s.add(first1(k)+"+"+last1(k));
    return ""+s;
   }

  String printIntegerPairs() {return ""+this;}                                                                          // Alternative name to print integer pairs

//D1 Tests                                                                                                              // Tests

  static void test_pack()
   {sayCurrentTestName();

    final long a = key1(2,3);
    ok(f("%016x", a), "0000000200000003");
    ok(first1(a), 2);
    ok(last1(a), 3);

    final long b = key1(-2, 3);
    ok(f("%016x", b), "fffffffe00000003");
    ok(first1(b), -2);
    ok(last1(b),  3);

    final long c = key1(2, -3);
    ok(f("%016x", c), "00000002fffffffd");
    ok(first1(c),  2);
    ok(last1(c), -3);

    final long d = key1(-2, -3);
    ok(f("%016x", d), "fffffffefffffffd");
    ok(first1(d), -2);
    ok(last1(d), -3);
   }

  class TestSearch extends Search
   {final StringJoiner s = new StringJoiner(",");
    TestSearch(int A) {run(A);}
    void process(int Key) {s.add(""+Key);}
   }

  static void test_pair()
   {sayCurrentTestName();

    final ValidPairs m = new ValidPairs();

    m.put1(1, 3);
    m.put1(1, 2);
    m.put1(2, 1);
    m.put1(2, 2);
    m.put1(3, 1);

    ok(m.size(), 5);

    ok(m.has(2, 1), true);
    ok(m.has(4, 2), false);
    ok(""+m.new TestSearch(1).s, "2,3");
    ok(""+m.new TestSearch(2).s, "1,2");
    ok(""+m.new TestSearch(3).s, "1");

    ok(""+m, "1+2,1+3,2+1,2+2,3+1");

    m.del(3,1); ok(""+m, "1+2,1+3,2+1,2+2");
    m.del(2);   ok(""+m, "1+2,1+3");
    m.del();    ok(""+m, "");
   }

  static void oldTests()                                                                                                // Tests thought to be in good shape
   {if (runTest( 1)) test_pack();
    if (runTest( 2)) test_pair();
   }

  static void newTests()                                                                                                // Tests being worked on
   {//oldTests();
    test_pack();
    test_pair();
   }

  public static void main(String[] args)                                                                                // Test if called as a program
   {mainArguments = args;                                                                                               // Test groups if supplied
    try                                                                                                                 // Get a traceback in a format clickable in Geany if something goes wrong to speed up debugging.
     {if (github_action) oldTests(); else newTests();                                                                   // Tests to run
      //if (coverageAnalysis) coverageAnalysis(12);                                                                     // Coverage analysis
      //say(subPrint());
      testSummary();                                                                                                    // Summarize test results
      System.exit(testsFailed);
     }
    catch(Exception e)                                                                                                  // Get a traceback in a format clickable in Geany
     {say(e);
      say(fullTraceBack(e));
      System.exit(1);
     }
   }
 }
