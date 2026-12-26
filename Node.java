//----------------------------------------------------------------------------------------------------------------------
// Node of a B-tree implemented using distributed sparse slots: the common
// construction, layout and slot handling of a leaf and a branch.
// Philip R Brenan at appaapps dot com, Appa Apps Ltd Inc., 2026
//----------------------------------------------------------------------------------------------------------------------
package com.AppaApps.Silicon;                                                                                           // Btree in a block on the surface of a silicon chip.

import java.util.*;

abstract class Node extends Program implements Program.Locatable                                                        // A node in a B-tree: a leaf or a branch
 {final int         maxSize;                                                                                            // The maximum number of entries in a node of the tree
  final Slots         slots;                                                                                            // Slots used to order keys in node
  final Int              at;                                                                                            // Node containing leaf or branch in memory
  Memory.Ref  mainMemoryRef = null;                                                                                     // Byte memory reference containing the tree
  final Memory.Ref refSlots;                                                                                            // The slot associated with each key being used
  final Memory.Ref  refData;                                                                                            // Data associated with each key: a value in a leaf, a child node index in a branch
  final Build        build;                                                                                             // Build used to construct this node
  final Int        MaxSize;                                                                                             // Constant maximum size of node
  final String        name;                                                                                             // Leaf or Branch, used in labels
  final String        kind;                                                                                             // leaf or branch, used in labels

//D1 Construction                                                                                                       // Construct and layout a node

  static class Build                                                                                                    // Parameters describing a node
   {Integer                 maxSize;                                                                                    // Maximum number of keys in node
    Int                          at;                                                                                    // The location of the node
    boolean               immediate = true;                                                                             // Immediate execution mode
    Program                  parent;                                                                                    // Parent program if any
    Memory.Ref        mainMemoryRef;                                                                                    // Program memory to be used
    MemoryPositions memoryPositions;                                                                                    // Layout of memory
    Slots.Build               slots;                                                                                    // Bytes needed for slots

    Build immediate (boolean Immediate ) {immediate     = Immediate; return this;}
    Build   maxSize (int     MaxSize   ) {maxSize       = MaxSize;   return this;}
    Build    memory (Memory.Ref Ref    ) {mainMemoryRef = Ref;       return this;}
    Build    parent (Program Parent    ) {parent        = Parent;    return this;}
    Build        at (Int     At        ) {at            = At;        return this;}

    Program.Build build ()                                                                                              // Create a description of the needed containing program
     {final Program.Build p = new Program.Build();                                                                      // Description of containing program
      final Slots.Build   s = slots = new Slots.Build().numberOfKeys(maxSize);
      final Program.Build S = s.build();                                                                                // Has the side effect of computing the size of the slots
      memoryPositions       = memoryPositions();
      if (mainMemoryRef == null) p.memory(size());                                                                      // Allocate memory for testing if no main memory has been supplied
      if (parent        != null) p.parent(parent);
      p.immediate(immediate);
      return p;
     }

    MemoryPositions memoryPositions () {return new MemoryPositions();}                                                  // Layout of memory, overridden by a branch to add top and level

    class MemoryPositions                                                                                               // Layout of memory
     {final int posMark  = 0;                                                                                           // A tree consists of nodes: leaves and branches. This field tells us which one we have
      final int posSlots = posMark  + 1;                                                                                // Slots holding the keys for this node
      final int posData  = posSlots + slots.size();                                                                     // Data associated with the keys in this node

      int size () {return posData + dataUnits();}                                                                       // Size of memory holding a leaf; a branch overrides this to add top and level
     }

    int      size () {return memoryPositions.size();}                                                                   // Units needed for the node
    int dataUnits () {return maxSize;}                                                                                  // Units needed for the data
   }

  Node(Build Build, String Name, int MinSize, boolean Even)                                                             // Create a description of a node
   {super(Build.build());                                                                                               // Program for node
    build         = Build;
    name          = Name;
    kind          = Name.toLowerCase();
    maxSize       = Build.maxSize;
    if ((maxSize % 2 == 0) != Even) stop("MaxSize should be " + (Even ? "even not odd:" : "odd not even:"), maxSize);    // Not strictly true but slightly easier to cope with
    if (maxSize < MinSize)          stop("MaxSize must be at least " + MinSize + ":",     maxSize);
    final Build.MemoryPositions m = build.memoryPositions;
    mainMemoryRef = Build.mainMemoryRef != null ? Build.mainMemoryRef : mainMemory.new Ref();                           // Either a reference to some memory has been supplied or create a reference to some locally allocated memory to contain the node
    refSlots      = mainMemoryRef.step(m.posSlots);                                                                     // Slots provide an order to order the keys which are stored unordered. Using one level of indirection to the keys speeds up insertions by allowing the narrower slot references to be moved rather than the wider keys
    refData       = mainMemoryRef.step(m.posData);                                                                      // Data associated with the keys
    at            = new Int(Name + " at");                                                                              // Node containing leaf or branch in memory
    if (build.at != null) at.set(build.at);                                                                             // The location of the node, if supplied
    slots         = new Slots(new Slots.Build().numberOfKeys(maxSize).memory(refSlots).parent(program()).at(at));       // Slots for node
    MaxSize       = new Int("maximum size of " + kind + ":", maxSize());                                                // Constant maximum size of node
   }

  void unlockNode () {program().freeLock(at);}                                                                          // Unlock a node

  public Int  getLocation ()                     {return at;}                                                           // The location of this node in memory
  int             maxSize ()                     {return maxSize;}                                                      // Number of key/data pairs in the node
  abstract Int       data (Int Index);                                                                                  // Get data at a direct index, directly in a leaf and remotely in a branch
  Int            slotData (Int Index)            {return data(keyIndex(Index));}                                        // Get data at a slot index
  int                data (int Index)            {return refData.getInt(Index);}                                        // Get data at an index
  int         bytesNeeded ()                     {return build.size();}                                                 // Number of bytes needed to contain a node
  void               copy (Node Source)          {mainMemoryRef.copy(Source.mainMemoryRef, bytesNeeded());}             // Copy one node into another node

  Bint          firstSlot ()                     {return slots.firstSlot();}                                            // First occupied slot
  Bint           lastSlot ()                     {return slots.lastSlot();}                                             // Last occupied slot

  Int           keyIndex (Int Index)             {return slots.getSlotToKeyIndex(Index);}                               // The index of the key from the index of the slot in the node
  Int           keyValue (Int Index)             {return slots.getSlotToKeyValue(Index);}                               // The value of the key from the index of the slot in the node

  Bit empty ()                                                                                                          // Is a remote node empty; for a branch this means the body is empty, the top child remains
   {final Bit e = new Bit("empty " + kind);
    new RemoteExecution(at, computables(refSlots.base), e)
     {void remoteExecutionBody()
       {e.set(slots.empty());
       }
     };
    return e;
   }

  Bit full ()                                                                                                           // Is a remote node full; for a branch this means the body is full, with the top child in addition
   {final Bit e = new Bit("full " + kind);

    new RemoteExecution(at, computables(refSlots.base), e)
     {void remoteExecutionBody()
       {e.set(slots.full());
       }
     };
    return e;
   }

  Int count ()                                                                                                          // Count number of key value pairs in a remote node; for a branch this counts the body only
   {final Int c = new Int("count key/value pairs in " + kind);
    new RemoteExecution(at, computables(refSlots.base), c)
     {void remoteExecutionBody()
       {c.set(slots.count());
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
      //if (coverageAnalysis && github_action) coverageAnalysis(12);                                                      // Coverage analysis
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

 }
