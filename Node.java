//----------------------------------------------------------------------------------------------------------------------
// Node of a B-tree implemented using distributed sparse slots: a node is its
// slots, with the data associated with its keys held after them in memory.
// Philip R Brenan at appaapps dot com, Appa Apps Ltd Inc., 2026
//----------------------------------------------------------------------------------------------------------------------
package com.AppaApps.Silicon;                                                                                           // Btree in a block on the surface of a silicon chip.

import java.util.*;

abstract class Node extends Slots implements Program.Locatable                                                          // A node in a B-tree: a leaf or a branch, and the slots that order its keys
 {final int        maxSize;                                                                                             // The maximum number of entries in a node of the tree, the same number as the numberOfKeys of its slots
  final Memory.Ref refNode;                                                                                             // The whole node in memory: mark, slots, data, and for a branch top and level. The mainMemoryRef inherited from Slots is the slots alone, stepped over the mark
  final Memory.Ref refData;                                                                                             // Data associated with each key: a value in a leaf, a child node index in a branch
  final Build        build;                                                                                             // Build used to construct this node, hiding the Slots build translated from it
  final Int        MaxSize;                                                                                             // Constant maximum size of node
  final String        name;                                                                                             // Leaf or Branch, used in labels
  final String        kind;                                                                                             // leaf or branch, used in labels

//D1 Construction                                                                                                       // Construct and layout a node

  static class Build                                                                                                    // Parameters describing a node
   {Integer                 maxSize;                                                                                    // Maximum number of slot key integers in node
    int              logicalKeySize = 1;                                                                                // Length of a logical key in Java integers
    Int                          at;                                                                                    // The location of the node
    boolean               immediate = true;                                                                             // Immediate execution mode
    Program                  parent;                                                                                    // Parent program if any
    Memory.Ref        mainMemoryRef;                                                                                    // Program memory to be used, holding the whole node
    MemoryPositions nodeMemoryPositions;                                                                                // Layout of memory
    int                    slotsSize;                                                                                   // Units needed for the slots in the node

    Build      immediate (boolean Immediate ) {immediate      = Immediate;  return this;}
    Build        maxSize (int     MaxSize   ) {maxSize        = MaxSize;    return this;}
    Build logicalKeySize (int     KeyMaxSize) {logicalKeySize = KeyMaxSize; return this;}
    Build         memory (Memory.Ref Ref    ) {mainMemoryRef  = Ref;        return this;}
    Build         parent (Program Parent    ) {parent         = Parent;     return this;}
    Build             at (Int     At        ) {at             = At;         return this;}

    void build ()                                                                                                       // Lay out the node: mark, slots, data, and for a branch top and level
     {final Slots.Build s = new Slots.Build().maxNumberOfKeys(maxSize).logicalKeySize(logicalKeySize);
      s.build();                                                                                                        // Has the side effect of computing the size of the slots
      slotsSize           = s.memoryPositions.size();
      nodeMemoryPositions = nodeMemoryPositions();
     }

    MemoryPositions nodeMemoryPositions () {return new MemoryPositions();}                                              // Layout of memory, overridden by a branch to add top and level

    class MemoryPositions                                                                                               // Layout of memory
     {final int posMark  = 0;                                                                                           // A tree consists of nodes: leaves and branches. This field tells us which one we have
      final int posSlots = posMark  + 1;                                                                                // Slots holding the keys for this node
      final int posData  = posSlots + slotsSize;                                                                        // Data associated with the keys in this node

      int size () {return posData + dataUnits();}                                                                       // Size of memory holding a leaf; a branch overrides this to add top and level
     }

    int      size () {return nodeMemoryPositions.size();}                                                               // Units needed for the node
    int dataUnits () {return maxSize;}                                                                                  // Units needed for the data
   }

  private static Slots.Build slotsBuild (Build Build, String Name, int MinSize, boolean Even)                           // Translate the parameters of a node into the parameters of its slots, checking the size before any code is generated
   {final int maxSize = Build.maxSize;
    if ((maxSize % 2 == 0) != Even) stop("MaxSize should be " + (Even ? "even not odd:" : "odd not even:"), maxSize);   // Not strictly true but slightly easier to cope with
    if (maxSize < MinSize)          stop("MaxSize must be at least " + MinSize + ":",     maxSize);
    if (Build.logicalKeySize < 1)       stop("KeyMaxSize must be at least 1:",                Build.logicalKeySize);            // A logical key is at least one integer long
    if (maxSize < Build.logicalKeySize) stop("MaxSize must be at least KeyMaxSize:",          maxSize);                     // The node must be able to hold at least one whole logical key when cleared, with no common prefix
    Build.build();                                                                                                      // Lay out the node so that the slots know where they sit in it and how much memory the node needs
    return new Slots.Build().maxNumberOfKeys(maxSize).logicalKeySize(Build.logicalKeySize).immediate(Build.immediate)
     .parent(Build.parent).memory(Build.mainMemoryRef).memory(Build.size()).offset(Build.nodeMemoryPositions.posSlots)
     .at(Build.at).atName(Name + " at");                                                                                // The slots are stepped over the mark, allocate the whole node if no memory has been supplied, and copy the location into a variable of their own
   }

  Node(Build Build, String Name, int MinSize, boolean Even)                                                             // Create a description of a node
   {super(slotsBuild(Build, Name, MinSize, Even));                                                                      // The node is its slots
    build         = Build;
    name          = Name;
    kind          = Name.toLowerCase();
    maxSize       = Build.maxSize;
    refNode       = Build.mainMemoryRef != null ? Build.mainMemoryRef : mainMemory.new Ref();                           // Either a reference to some memory has been supplied or create a reference to some locally allocated memory to contain the node
    refData       = refNode.step(build.nodeMemoryPositions.posData);                                                    // Data associated with the keys
    MaxSize       = new Int("maximum size of " + kind + ":", maxSize());                                                // Constant maximum size of node
   }

  protected final void slotsCode () {}                                                                                  // Not a node hook: the Slots constructor calls it before the node fields are set, leafCode and branchCode are called after construction instead

  void unlockNode () {program().freeLock(at);}                                                                          // Unlock a node

  public Int  getLocation ()                     {return at;}                                                           // The location of this node in memory
  int             maxSize ()                     {return maxSize;}                                                      // Number of key/data pairs in the node
  abstract Int       data (Int Index);                                                                                  // Get data at a direct index, directly in a leaf and remotely in a branch
  Int            slotData (Int Index)            {return data(keyIndex(Index));}                                        // Get data at a slot index
  int                data (int Index)            {return refData.getInt(Index);}                                        // Get data at an index
  int         bytesNeeded ()                     {return build.size();}                                                 // Number of bytes needed to contain a node, as opposed to the size of its slots
  void               copy (Node Source)          {refNode.copy(Source.refNode, bytesNeeded());}                         // Copy one node into another node, as opposed to copying the slots alone

  Int           keyIndex (Int Index)             {return getSlotToKeyIndex(Index);}                                     // The index of the key from the index of the slot in the node
  Int           keyValue (Int Index)             {return getSlotToKeyValue(Index);}                                     // The value of the key from the index of the slot in the node

  Bit empty ()                                                                                                          // Is a remote node empty; for a branch this means the body is empty, the top child remains
   {final Bit e = new Bit("empty " + kind);
    new RemoteExecution(at, computables(refNode.base), e)
     {void remoteExecutionBody()
       {e.set(emptySlots());
       }
     };
    return e;
   }

  Bit full ()                                                                                                           // Is a remote node full; for a branch this means the body is full, with the top child in addition
   {final Bit e = new Bit("full " + kind);

    new RemoteExecution(at, computables(refNode.base), e)
     {void remoteExecutionBody()
       {e.set(fullSlots());
       }
     };
    return e;
   }

  Int count ()                                                                                                          // Count number of key value pairs in a remote node; for a branch this counts the body only
   {final Int c = new Int("count key/value pairs in " + kind);
    new RemoteExecution(at, computables(refNode.base), c)
     {void remoteExecutionBody()
       {c.set(countSlots());
       }
     };
    return c;
   }

  abstract StringBuilder print ();                                                                                      // Print the node

  public String toString () {return ""+print();}                                                                        // Print node

//D1 Tests                                                                                                              // Tests

  void testsStartHere () {super.testsStartHere();}                                                                      // Divider between code to be tested and code to drive testing

  static void oldTests()                                                                                                // Tests thought to be in good shape
   {if (runTest( 1)) {}
    if (runTest( 2)) {}
    if (runTest( 3)) {}
    if (runTest( 4)) {}
    if (runTest( 5)) {}
    if (runTest( 6)) {}
    if (runTest( 7)) {}
    if (runTest( 8)) {}
    if (runTest( 9)) {}
    if (runTest(10)) {}
   }

  static void newTests()                                                                                                // Tests being worked on
   {oldTests();
   }

  public static void main(String[] args)                                                                                // Test if called as a program
   {mainArguments = args;                                                                                               // Test groups if supplied
    try                                                                                                                 // Get a traceback in a format clickable in Geany if something goes wrong to speed up debugging.
     {if (github_action) oldTests(); else newTests();                                                                   // Tests to run
      //if (coverageAnalysis && github_action) coverageAnalysis(12);                                                    // Coverage analysis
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
