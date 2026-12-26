//----------------------------------------------------------------------------------------------------------------------
// Btree with nodes implemented as distributed, sparse, indexed arrays
// Philip R Brenan at appaapps dot com, Appa Apps Ltd Inc., 2026
//----------------------------------------------------------------------------------------------------------------------
// Optimize merges by merging into the most full node from the least full node
package com.AppaApps.Silicon;                                                                                           // Btree in a block on the surface of a silicon chip.

import java.util.*;
import java.io.*;
import java.nio.*;
import java.nio.file.*;

class Tree extends Program                                                                                              // A tree that translates keys into values to be implemented as an application specific integrated circuit. See the comment at the bottom of this file for a description of the different tree structures to be implemented. Currently, only Normal Tree Mode is available. The other modes are intended to address some of its limitations and offer significant performance and memory-efficiency improvements. For example, Hashing Tree Mode should provide faster access through multiple independent tree roots, while Key Folding Mode avoids the wasted memory associated with storing fixed-length keys when much of their content is shared.
 {final int            maxLeafSize;                                                                                     // The maximum number of slot key integers in a leaf of the tree
  final int          maxBranchSize;                                                                                     // The maximum number of slot key integers in a branch of the tree
  final int             keyMaxSize;                                                                                     // The length of a logical key in Java integers
  final BitSet           usedChain;                                                                                     // Nodes currently in use, Using a bitset makes it easy to check whether a given node is allocated or free in log time
  final int          numberOfNodes;                                                                                     // Maximum number of leaves plus branches in this tree
  final int  maximumNumberOfLevels;                                                                                     // Maximum number of levels in tree to prevent runaways while debugging
  final int               nodeSize;                                                                                     // The size of each node in the tree: a node must be able to hold a branch or a leaf
  final int       logTwoSizeOfNode;                                                                                     // Log two of the size of a node
  final Memory.Ref   mainMemoryRef;                                                                                     // Memory used by tree leaves and branches
  final Memory.Ref        refNodes;                                                                                     // The nodes associated with this tree
  final Memory.Ref    refUsedChain;                                                                                     // The used chain for this tree represented as a bit set
  final Memory.Ref        refCount;                                                                                     // The number of keys in this tree over all leaves
  final Memory.Ref       refHeight;                                                                                     // The height of the tree
  final Build                build;                                                                                     // Memory containing the tree base followed by the leaves and branches of the tree
  final int    linesToPrintABranch = 4;                                                                                 // The number of lines required to print a branch
  final Memory           mergePath;                                                                                     // Memory for the steps taken along the merge path - each integer corresponds to the location of a branch in the path from the root to the leaf that should contain the key
  final String          memoryFile;                                                                                     // An optional file containing the contents of memory for this tree
  final static int usedChainOffset = 0, countOffset = 1, heightOffset = 2;                                              // Offset of control areas beyond the nodes comprising the tree
  final Build.AddressToArea addressToArea;                                                                              // Translate memory addresses into server memory areas
  final Int       usedChainAreaInt;                                                                                     // Constant location of used chain area of memory
  final Int           countAreaInt;                                                                                     // Constant location of count area of memory
  final Int          heightAreaInt;                                                                                     // Constant location of height area of memory

//D1 Construction                                                                                                       // Construct and layout a tree

  final static class Build                                                                                              // Parameters describing a tree
   {boolean               immediate = true;                                                                             // Immediate execution mode
    boolean            clientServer = false;                                                                            // Client server mode
    int                  branchSize;                                                                                    // Size of a branch
    int                    leafSize;                                                                                    // Size of a leaf
    int                    nodeSize;                                                                                    // Size of a node: a leaf or a branch whichever is bigger. By using fixed size memory allocation we greatly simplify memory allocation - so it is worth adjusting the branch and leaf sizes to be as equal as possible.
    int            logTwoSizeOfNode;                                                                                    // Log two size of a node in the tree

    int                 maxLeafSize =  4;
    int               maxBranchSize =  3;
    int                  keyMaxSize =  1;
    int               numberOfNodes = 99;

    String                     name;
    String               memoryFile;
    BitSet.Build          usedChain;
    Branch.Build             branch;
    Leaf  .Build               leaf;
    int         unitsNeededForNodes;                                                                                    // Bytes needed for all the nodes
    int          unitsNeededForFree;                                                                                    // Bytes needed for used chain
    AddressToArea     addressToArea;                                                                                    // Translate addresses in main memory to areas of memory controlled by each server
    MemoryPositions memoryPositions;                                                                                    // Layout of memory

    Build     immediate (boolean Immediate    ) {immediate     = Immediate;     return this;}
    Build   maxLeafSize (int     MaxLeafSize  ) {maxLeafSize   = MaxLeafSize  ; return this;}
    Build maxBranchSize (int     MaxBranchSize) {maxBranchSize = MaxBranchSize; return this;}
    Build    keyMaxSize (int       KeyMaxSize) {keyMaxSize    = KeyMaxSize;   return this;}
    Build numberOfNodes (int     NumberOfNodes) {numberOfNodes = NumberOfNodes; return this;}
    Build          name (String  Name)          {name          = Name;          return this;}
    Build            cs (boolean ClientServer)  {clientServer  = ClientServer;  return this;}
    Build    memoryFile (String  MemoryFile)    {memoryFile    = MemoryFile;    return this;}

    Program.Build build()                                                                                               // Describe the program used to execute the tree algorithm
     {final Program.Build p = new Program.Build();                                                                      // Description of containing program
      usedChain             = new BitSet .Build().bitSize(numberOfNodes); usedChain.build();                            // Size of used chain
      branch                = new Branch .Build().maxSize(maxBranchSize).keyMaxSize(keyMaxSize); branch.build();         // Size of a branch
      leaf                  = new Leaf   .Build().maxSize(maxLeafSize)  .keyMaxSize(keyMaxSize); leaf  .build();         // Size of a leaf
      leafSize              = leaf.size();
      branchSize            = branch.size();
      nodeSize              = nextPowerOfTwo(max(branchSize, leafSize));                                                // Next power of two to make it easy to find the node we are in for a given address and hence set locking
      logTwoSizeOfNode      = logTwo(nodeSize);                                                                         // Log two size of a node in the tree
      unitsNeededForNodes   = numberOfNodes * nodeSize;
      unitsNeededForFree    = usedChain.units();
      memoryPositions       = new MemoryPositions();

      if (clientServer && immediate) stop("Immediate must be false when client server mode has been selected by cs()"); // Clients server mode requires delayed mode execution which is not the default execution mode

      if (name != null) p.name(name);                                                                                   // Optional name of program containing tree code
      p.memory(size(), addressToArea = new AddressToArea());                                                            // Memory size and address to area lambda
      p.immediate(immediate);                                                                                           // Immediate or delayed execution mode
      if (memoryFile != null) p.load(memoryFile);                                                                       // Load memory from this file if possible
      if (clientServer) p.cs(numberOfNodes+heightOffset+1);                                                             // Number of separate memory areas
      return p;
     }

    class MemoryPositions                                                                                               // Layout of memory
     {final int posNodes     = 0;                                                                                       // A tree consists of nodes: leaves and branches. This field tells us which one we have
      final int posUsedChain = posNodes     + unitsNeededForNodes;                                                      // Used chain
      final int posCount     = posUsedChain + unitsNeededForFree;                                                       // Number of key/value pairs
      final int posHeight    = posCount     + 1;                                                                        // Height of tree
      final int size         = posHeight    + 1;                                                                        // Size of memory holding tree
     }

    int size () {return memoryPositions.size;}                                                                          // Bytes needed for the slots

    class AddressToArea extends Program.AddressToArea                                                                   // Translate addresses into areas in memory to be locked
     {Program program;
      final int logTwo;                                                                                                 // Lock number is normally the index of the node
      final int usedChain;                                                                                              // Lock number for used chain
      final int count;                                                                                                  // Lock number for count field
      final int height;                                                                                                 // Lock number for height field
      final int nodes;                                                                                                  // Lock number for height field

      AddressToArea()                                                                                                   // Overridable convert an address in memory to a lock index
       {logTwo    = logTwoSizeOfNode;                                                                                   // Lock number is normally the index of the node
        usedChain = memoryPositions.posUsedChain;                                                                       // Lock number for used chain
        count     = memoryPositions.posCount;                                                                           // Lock number for count field
        height    = memoryPositions.posHeight;                                                                          // Lock number for height field
        nodes     = numberOfNodes;                                                                                      // Lock number for height field
       }

      int addressToArea(int Address)                                                                                    // Overridable convert an address in memory to a lock index
       {if (Address < usedChain) return Address >>> logTwoSizeOfNode;                                                   // Lock number is normally the index of the node
        if (Address < count)     return numberOfNodes + usedChainOffset;                                                // Lock number for used chain
        if (Address < height)    return numberOfNodes + countOffset;                                                    // Lock number for count field
                                 return numberOfNodes + heightOffset;                                                   // Lock number for height field
       }

      Int addressToArea(Int Address)                                                                                    // Overridable convert an address in memory to a lock index
       {final Program P = program;
        final Int     a = Address.dup();

        P.new If (Address.lt(usedChain))
         {void Then() {a.down(logTwoSizeOfNode);}                                                                       // Nodes
          void Else()
           {P.new If (Address.lt(count))
             {void Then() {a.set(numberOfNodes + usedChainOffset);}                                                     // Used chain
              void Else()
               {P.new If (Address.lt(height))
                 {void Then() {a.set(numberOfNodes + countOffset);}                                                     // Count
                  void Else() {a.set(numberOfNodes + heightOffset);}                                                    // Height
                 };
               }
             };
           }
         };
        return a;
       }
     }
   }

  Tree(Build Build)                                                                                                     // Create the tree
   {super(Build.build());
    build            = Build;                                                                                           // Record build parameter list
    maxLeafSize      = Build.maxLeafSize;                                                                               // The maximum number of entries in a leaf
    maxBranchSize    = Build.maxBranchSize;                                                                             // The maximum number of entries in a branch
    keyMaxSize       = Build.keyMaxSize;                                                                                // The length of a logical key in Java integers
    numberOfNodes    = Build.numberOfNodes;                                                                             // The maximum number of leaves and branches combined
    maximumNumberOfLevels = logTwo(numberOfNodes);                                                                      // The maximum number of levels needed to step down through the tree because it is so well balanced
    memoryFile       = Build.memoryFile;                                                                                // Load tree memory from this file if supplied

    final String  m  = "The maximum ";
    final String  m1 = m + "leaf size must be 2 or more, not: "   +maxLeafSize;
    final String  m2 = m + "branch size must be 3 or more, not: " +maxBranchSize;
    final String  m3 = m + "branch size must be odd, not: "       +maxBranchSize;

    final boolean b1 = maxLeafSize       <  2;                                                                          // Size checks
    final boolean b2 = maxBranchSize     <  3;
    final boolean b3 = maxBranchSize % 2 == 0;

    if (b1 && !b2 && !b3) stop(m1); else if (b1) say(m1);                                                               // Check parameters and describe any errors
    if (b2        && !b3) stop(m2); else if (b2) say(m2);
    if (b3              ) stop(m3);
    nodeSize         = build.nodeSize;                                                                                  // Size of a node in the tree
    logTwoSizeOfNode = logTwo(nodeSize);                                                                                // Size of a node in the tree
    mainMemoryRef    = mainMemory.new Ref();                                                                            // Memory used by tree
    refNodes         = mainMemoryRef.step(build.memoryPositions.posNodes);                                              // Memory for nodes
    refUsedChain     = mainMemoryRef.step(build.memoryPositions.posUsedChain);                                          // Memory for used chain
    refCount         = mainMemoryRef.step(build.memoryPositions.posCount);                                              // Memory for key count
    refHeight        = mainMemoryRef.step(build.memoryPositions.posHeight);                                             // Memory for height of tree
    mergePath        = new Memory(mnl2(), "mergePath", new Memory.ReadWrite(), null, null);                             // Memory for the steps taken along the merge path - each integer corresponds to the location of a branch in the path from the root to the leaf that should contain the key
    addressToArea    = build.addressToArea;                                                                             // Record address to area translate function for this tree
    addressToArea.program = (Program)this;                                                                              // Update address to area translation with the program associated with this tree as the class "AddressToArea" had to be declared as static to make it possible to construct a parameter list describing the tree to be created
    usedChainAreaInt = new Int("used chain area", usedChainArea());                                                     // Constant location of used chain area of memory
    countAreaInt     = new Int("count area",      countArea());                                                         // Constant location of count area of memory
    heightAreaInt    = new Int("height area",     heightArea());                                                        // Constant location of height area of memory

    usedChain        = new BitSet(build.usedChain.memory(refUsedChain).parent(this));                                   // Memory for used chain

    if (memoryFile == null)                                                                                             // Initialize the tree unless memory has been reloaded from a prior snap shot
     {height(One);                                                                                                      // Current height of the tree is the one leaf root
      leaf();                                                                                                           // Initialize the root as a leaf and unlock it
     }
    initializationCodeSize = codeSize();                                                                                // Record the extent of the initialization code so that we can run this far on each server to initialize it.

    treeCode();
   }

  protected void treeCode () {}                                                                                         // Override to apply code to the tree

  int usedChainArea () {return numberOfNodes + usedChainOffset;}                                                        // Lock number / area for used chain
  int     countArea () {return numberOfNodes + countOffset;}                                                            // Lock number / area for count field
  int    heightArea () {return numberOfNodes + heightOffset;}                                                           // Lock number / area for height field

  private int   mnl () {return maximumNumberOfLevels;}                                                                  // Maximum number of levels
  private int  mnl2 () {return maximumNumberOfLevels << 1;}                                                             // Twice the maximum number of levels to make sure that we really do have enough space to describe a path through the tree

  private Int      allocate ()                                                                                          // Allocate a leaf or a branch using the first free node on the used chain
   {final Int a = new Int("allocated node");

    new RemoteExecution(usedChainAreaInt, false, computables(), a)                                                      // Return index of allocated area
     {void remoteExecutionBody()
       {final Bint A = usedChain.firstZero();                                                                           // First unused element
        if (immediate() && A.notValid().b()) stop("No more memory available for allocation of leaves or branches");     // Out of memory check
        a.set(A);                                                                                                       // Allocated node
        usedChain.set(a);                                                                                               // Add indexed node to used chain
       }
     };

    return a;                                                                                                           // Return index of allocated node
   }

  private void free (Int Free)                                                                                          // Free a leaf or a branch and invalidate its contents
   {if (immediate() && !usedChain.getBit(Free).b())                                                                     // Complain if the node has already been set
     {stop("Attempting to free a branch or leaf that has already been freed:", Free);
     }

    new RemoteExecution(usedChainAreaInt, false, computables(Free))
     {void remoteExecutionBody()
       {usedChain.clear(Free);                                                                                          // Node no longer in use
       }
     };
    freeLock(Free);                                                                                                     // Free any lock on the area
   }

  private void free (Locatable Free) {free(Free.getLocation());}                                                        // Free a leaf or a branch and invalidate its contents

  Int usedChainCount()                                                                                                  // Count the number of entries on the used chain
   {final Int c = new Int("used chain count");
    new RemoteExecution(usedChainAreaInt, false, computables(), c)
     {void remoteExecutionBody()
       {c.set(usedChain.countAllOnes());
       }
     };
    return c;
   }

  private Bit isAllocated (Int Node)                                                                                    // Check whether a node is allocated
   {final Bit f = usedChain.getBit(Node); return f;
   }

  private Int nodeAddress (Int Node)                                                                                    // Convert an index to a byte address of node in memory
   {if (immediate())
     {if (Node.gt(numberOfNodes).b())  stop("Node too big:", Node);                                                     // Check in range
      if (!usedChain.getBit(Node).b()) stop("Attempting to access a branch or leaf that has been freed:", Node);        // Complain if the node is not in use
     }
    return Node.Mul(nodeSize);                                                                                          // Actual byte position of this node in memory
   }

  private enum BranchOrLeaf                                                                                             // Branch or leaf
   {leaf(1), branch(2);
    private final int value;
    BranchOrLeaf (int Value) {value = Value;}
    int value ()             {return value;}
   }

  final Int Leaf   = new Int("Leaf",   BranchOrLeaf.leaf  .value());                                                    // Values of branch or leaf as constant integers
  final Int Branch = new Int("Branch", BranchOrLeaf.branch.value());

  Int branchOrLeafAsInt (BranchOrLeaf BOL) {return BOL == BranchOrLeaf.leaf ? Leaf : Branch;}                           // Values of branch or leaf enum elements as integers

  Int                root () {return Zero;}                                                                             // The root is always at node zero
  private Bit  isRootLeaf () {return checkType(root(), BranchOrLeaf.leaf);}                                             // Whether the root is a leaf

  private Bit   checkType (Int Node, BranchOrLeaf Type)                                                                 // Check the type of a node remotely
   {final Int t = new Int("t");
    new RemoteExecution(Node, computables(Node), t)                                                                     // Get type of memory area
     {void remoteExecutionBody()
       {t.set(mainMemory.getInt(nodeAddress(Node)));                                                                    // The type of the memory (Leaf or Branch) is held in the first integer of the memory
       }
     };

    final Bit r = new Bit(t.eq(Type.value()));
    return r;
   }

  private void setType (Int Node, BranchOrLeaf Type)                                                                    // Set the type of a node
   {new RemoteExecution(Node, computables(Node))
     {void remoteExecutionBody()
       {mainMemory.putInt(nodeAddress(Node), branchOrLeafAsInt(Type));
       }
     };
   }

  private Bit isBranch (Int Node) {return checkType(Node, BranchOrLeaf.branch);}                                        // Whether the indexed node a branch
  private Bit   isLeaf (Int Node) {return checkType(Node, BranchOrLeaf.leaf  );}                                        // Whether the indexed node a leaf

  private Leaf leaf (Int Node) {return leaf(Node, true);}                                                               // Index an existing leaf in memory            confirming that it really is a leaf
  private Leaf leaf (Int Node, boolean Check)                                                                           // Index an existing leaf in memory optionally confirming that it really is a leaf
   {if (immediate() && Check && !isLeaf(Node).b()) stop("Not a leaf:", Node);                                           // Check the location actually holds a leaf
    final Memory.Ref r = mainMemory.new Ref(false).setBase(nodeAddress(Node));                                          // Address leaf
    final Tree    tree = this;                                                                                          // Current tree

    return new Leaf(build.leaf.parent(program()).memory(r).at(Node));                                                   // Return locked leaf based at the indexed address
   }

  private Leaf makeLeaf (Int Node)                                                                                      // Make a leaf description from the specified node given the locked status of the node
   {final Leaf l = leaf(Node, false);

    new RemoteExecution(Node, computables(Node, l.refNode))
     {void remoteExecutionBody()
       {l.clear();
        setType(Node, BranchOrLeaf.leaf);
       }
     };
    return l;                                                                                                           // Return locked leaf
   }

  private Leaf leaf () {return makeLeaf(allocate());}                                                                   // Create and initialize a leaf description

  private Branch branch (Int Node) {return branch(Node, true);}                                                         // Describe an existing branch in memory            confirming that it really is a branch

  private Branch branch (Int Node, boolean Check)                                                                       // Describe an existing branch in memory optionally confirming that it really is a branch. This produces a small number of branches in delayed execution mode because branches are reused. In immediate execution mode it produces 15 times as may but as they are released promptly they have little effect on memory usage.  In either case the number of branches produced does not depend on the number of nodes in the tree or the width of a node.   Similar comments apply to leaves.
   {if (immediate() && Check && !isBranch(Node).b()) stop("Not a branch:", Node);                                       // Check the location actually holds a branch
    final Memory.Ref r = mainMemory.new Ref(false).setBase(nodeAddress(Node));                                          // Address branch
    final Tree   tree = this;                                                                                           // Current tree

    return new Branch(build.branch.parent(program()).memory(r).at(Node));                                               // Base branch at the indexed address
   }

  private Branch makeBranch (Int Node)                                                                                  // Describe a branch from the specified node
   {final Branch b = branch(Node, false);

    new RemoteExecution(Node, computables(Node, b.refNode))
     {void remoteExecutionBody()
       {b.clear();
        setType(Node, BranchOrLeaf.branch);
       }
     };
    return b;
   }

  private Branch branch () {return makeBranch(allocate());}                                                             // Create and initialize a branch description

  Int    count ()                                                                                                       // Count of tree
   {final Int c = new Int("Count");
    new RemoteExecution(countAreaInt, false, computables(), c)
     {void remoteExecutionBody()
       {c.set(refCount.getInt());
       }
     };
    return c;
   }

  void countInc ()                                                                                                      // Increment the count of the tree
   {new RemoteExecution(countAreaInt, false, computables())
     {void remoteExecutionBody()
       {refCount.putInt(refCount.getInt().inc());
       }
     };
   }

  void countDec ()                                                                                                      // Decrement the count of the tree
   {new RemoteExecution(countAreaInt, false, computables())
     {void remoteExecutionBody()
       {refCount.putInt(refCount.getInt().dec());
       }
     };
   }

  Int    height ()                                                                                                      // Height of tree
   {final Int h = new Int("Height");
    new RemoteExecution(heightAreaInt, false, computables(), h)
     {void remoteExecutionBody()
       {h.set(refHeight.getInt());
       }
     };
    return h;
   }

  void heightInc ()                                                                                                     // Increment the height of the tree
   {new RemoteExecution(heightAreaInt, false, computables())
     {void remoteExecutionBody()
       {refHeight.putInt(refHeight.getInt().inc());
       }
     };
   }

  void heightDec ()                                                                                                     // Decrement the height of the tree
   {new RemoteExecution(heightAreaInt, false, computables())
     {void remoteExecutionBody()
       {refHeight.putInt(refHeight.getInt().dec());
       }
     };
   }

  void height (Int Height)                                                                                              // Set the height of the tree
   {new RemoteExecution(heightAreaInt, false, computables(Height))
     {void remoteExecutionBody()
       {refHeight.putInt(Height);
       }
     };
   }

  StringBuilder dumpTree ()                                                                                             // Dump the tree
   {final StringBuilder s = new StringBuilder();
    final Int           f = usedChain.count();

    new I()                                                                                                             // Dump the tree statistics
     {void a()
       {s.setLength(0);
        s.append(f("Tree memory dump\n"));
        s.append(f("Leaf   size   : %4d\n", build.leafSize));
        s.append(f("Branch size   : %4d\n", build.branchSize));
        s.append(f("Node   size   : %4d\n", nodeSize));
        s.append(f("MaxLeafSize   : %4d\n", maxLeafSize));
        s.append(f("MaxBranchSize : %4d\n", maxBranchSize));
        s.append(f("KeyMaxSize    : %4d\n", keyMaxSize));
        s.append(f("NumberOfNodes : %4d\n", numberOfNodes));
        s.append(f("Allocations   : %4d\n", f.i()));
        s.append(f("Number of Keys: %4d\n", refCount .getInt(0)));
        s.append(f("Height        : %4d\n", refHeight.getInt(0)));
       }
      boolean trace () {return false;}
     };

    new ForCount(min(numberOfNodes, 20))                                                                                // Dump the leaves and branches
     {void body(Int Index)
       {new If(isAllocated(Index))
         {void Then()
           {new If (isLeaf(Index))
             {void Then() {final StringBuilder t = leaf  (Index).print(); new I() {void a() {s.append(t);} boolean trace() {return false;}};}
              void Else() {final StringBuilder t = branch(Index).print(); new I() {void a() {s.append(t);} boolean trace() {return false;}};}
             };
           }
         };
       }
     };
    return s;
   }

//D1 Private Methods                                                                                                    // Private methods supporting Find, insert and delete

  final class FirstEntry                                                                                                // Locate the first entry in the tree and return its key and data
   {final  Bint leaf = new Bint ("leaf index");                                                                         // First leaf
    final  Bint  key = new Bint ("key");                                                                                // First key in first leaf
    final  Int  data = new  Int ("data");                                                                               // Data associated with first key

    FirstEntry  ()                                                                                                      // Locate the first entry in the tree
     {final Int p = root().dup();                                                                                       // Start at root

      new For(mnl())                                                                                                    // Step down from branch to branch
       {void body(Int Index, Bit Continue)
         {new If (isLeaf(p))                                                                                            // On a leaf
           {void Then()
             {leaf.set(p);                                                                                              // Record leaf
              final Leaf.FirstEntry f = leaf(p).new FirstEntry();                                                       // Details of first entry in leaf
              new If (f.slot)                                                                                           // Leaf not empty
               {void Then()
                 {key .set(f.key);                                                                                      // Key from first slot
                  data.set(f.data);                                                                                     // Data associated with key
                 }
               };
             }
            void Else()                                                                                                 // On a branch
             {final Branch b = branch(p);                                                                               // Branch
              final Branch.FirstEntry f = b.new FirstEntry();                                                           // First entry in branch
              p.set(f.down);                                                                                            // Step down
              Continue.set();                                                                                           // Continue traverse towards a leaf
             }
           };
         }
       };

      if (immediate() && !leaf.valid().b()) stop("Find fell off the end of tree after this many searches:", mnl());
     }

    public String toString ()                                                                                           // Print the find results
     {immediateModeCheck();
      final StringBuilder s = new StringBuilder("First Entry: ");
      if (leaf.valid().b()) s.append(f("Leaf : %2d, key : %2d, data : %2d", leaf.i(), key.i(), data.i()));
      s.append("\n");
      return ""+s;
     }
   }

  final class LastEntry                                                                                                 // Locate the last entry in the tree and return its key and data
   {final  Bint leaf = new Bint ("leaf index");                                                                         // Last leaf
    final  Bint  key = new Bint ("key");                                                                                // Last key in last leaf
    final  Int  data = new  Int ("data");                                                                               // Data associated with last key

    LastEntry  ()                                                                                                       // Locate the last entry in the tree
     {final Int p = root().dup();                                                                                       // Start at root

      new For(mnl())                                                                                                    // Step down from branch to branch
       {void body(Int Index, Bit Continue)
         {new If (isLeaf(p))                                                                                            // On a leaf
           {void Then()
             {leaf.set(p);                                                                                              // Record leaf
              final Leaf l = leaf(p);                                                                                   // Details of leaf
              final Leaf.LastEntry f = l.new LastEntry();                                                               // Last used slot is the last entry
              new If (f.slot)
               {void Then()
                 {key .set(f.key);                                                                                      // Key from last slot
                  data.set(f.data);                                                                                     // Data associated with key
                 }
               };
             }
            void Else()                                                                                                 // On a branch
             {final Branch b = branch(p);                                                                               // Branch
              final Int    d = b.top();                                                                                 // Step through top as there are no entries in the body of the branch
              p.set(d);                                                                                                 // Step down
              Continue.set();                                                                                           // Continue traverse towards a leaf
             }
           };
         }
       };

      if (immediate && !leaf.valid().b()) stop("Find fell off the end of tree after this many searches:", mnl());
     }

    public String toString ()                                                                                           // Print the find results
     {immediateModeCheck();
      final StringBuilder s = new StringBuilder("Last Entry: ");
      if (leaf.valid().b()) s.append(f("Leaf : %2d, key : %2d, data : %2d", leaf.i(), key.i(), data.i()));
      s.append("\n");
      return ""+s;
     }
   }

  final class NextEntry                                                                                                 // Locate the next entry greater than the given key and return the located key and data if present
   {final  Bint leaf = new Bint ("leaf index");                                                                         // Last leaf
    final  Bint  key = new Bint ("key");                                                                                // Last key in last leaf
    final  Int  data = new  Int ("data");                                                                               // Data associated with last key

    NextEntry  (Int Key)                                                                                                // Locate the last entry in the tree
     {final FindLeafForNextKey f = new FindLeafForNextKey(Key);                                                         // Start at root
      final Leaf               l = leaf(f.leaf);
      final Leaf.FindLeafKeyGe n = l.new FindLeafKeyGe(f.key);                                                          // Find next key greater than or equal to the specified search key
      leaf.set(f.leaf);
      new If (n.slot)
       {void Then()
         {key .set(n.key);                                                                                              // Key from last slot
          data.set(n.data);                                                                                             // Data associated with key
         }
       };
     }

    public String toString ()                                                                                           // Print the find results
     {immediateModeCheck();
      final StringBuilder s = new StringBuilder("Next Entry: ");
      if (leaf.valid().b())
       {s.append(f("Leaf : %2d", leaf.ii()));
        if (key.valid().b()) s.append(f(", key : %2d, data : %2d", key.ii(), data.i()));
       }
      else s.append(" no leaf found");
      s.append("\n");
      return ""+s;
     }
   }

  abstract class Traverse                                                                                               // Traverse the tree processing each key, data pair in ascending order with the  option to terminate processing after any key
   {Traverse ()
     {final FirstEntry f = new FirstEntry();                                                                            // Start with the first key
      new If (f.key)
       {void Then()
         {final Int k = new Int("Key", f.key.i());
          final Bit c = new Bit("Continue").clear();
          traverse(new Int(0), f.key.i(), f.data, c);

          new If (c)                                                                                                    // Continue if caller requests more than the first key
           {void Then()
             {new Until()                                                                                               // Each following key as long as the caller shows interest
               {void body(Int Index, Bit Continue)
                 {final NextEntry n = new NextEntry(k);
                  new If (n.key)
                   {void Then() {traverse(Index.Inc(), n.key.i(), n.data, Continue); k.set(n.key.i());}
                   };
                 }
               };
             }
           };
         }
       };
     }
    abstract void traverse(Int Index, Int Key, Int Data, Bit Continue);                                                 // Override to process each key, data pair
   }

  private class FindLeafForKey                                                                                          // Find the leaf that should contain the specified key.  The leaf is returned with a read lock on it to prevent any modifications of the leaf before the caller has had a chance to process it.  Consequently the caller must release the read lock promptly
   {final  Int key  = new Int ("key");                                                                                  // Search key
    final  Int leaf = new Int("leaf index");                                                                            // Leaf that should contain the key. There will always be such a leaf as the tree starts off as a empty leaf. The leaf will be locked

    private FindLeafForKey (Int Key)                                                                                    // Find the specified key in a leaf in the tree
     {final Int  p = new  Int("position in tree").set(root());                                                          // Start at root
      final Bint q = new Bint("Previous branch");
      key.set(Key);                                                                                                     // Record the search key for posterity
      new For(mnl())                                                                                                    // Step down from branch to branch
       {void body(Int Index, Bit Continue)
         {new If (isLeaf(p))                                                                                            // On a leaf
           {void Then()
             {leaf.set(p);                                                                                              // Show the key and matching leaf, free the read lock after the key and data have been read from the leaf
              new If (q) {void Then() {freeLock(q.i());}};                                                              // Free parent branch if there is one
             }
            void Else()                                                                                                 // On a branch
             {final Branch.StepDown d = branch(p).new StepDown(key);                                                    // Step down details
              new If (q) {void Then() {freeLock(q.i());}};                                                              // Free parent branch if there is one
              q.set(p);
              p.set(d.node);                                                                                            // Step down to next level
              Continue.set();                                                                                           // Continue search
             }
           };
         }
       };
      if (immediate && !leaf.valid().b()) stop("Find fell off the end of tree after this many searches:", mnl());
     }

    public String toString ()                                                                                           // Print the find results
     {immediateModeCheck();
      final StringBuilder s = new StringBuilder(title()+" : "+printKey()+", "+leaf.valid().b()+"\n");
      s.append(leaf(leaf).print());
      return ""+s;
     }

    String printKey () {return ""+key;}                                                                                 // Key to print
    String    title () {return "FindLeafForKey";}                                                                       // Title
   }

  private final class FindLeafForNextKey extends FindLeafForKey                                                         // Find the leaf that should contain the next key after the specified key. Choosing the next key as the next key plus one works because the key in each branch slot is always equal to the largest key in its sub tree, so stepping one beyond this forces the search into the next sub tree.  Any key value can be used, we ae not dependent on stepping from actual key to actual key.  Searching for a key smaller than any key in the tree finds the first leaf although "FirstEntry" is faster. Searching for a key  larger than any key finds the last leaf although  "LastEntry" is more efficient. Finding a leyThe leaf is returned with a read lock on it to prevent any modifications of the leaf before the caller has had a chance to process it.  Consequently the caller must release the read lock promptly
   {private FindLeafForNextKey (Int Key) {super(Key.Inc());}                                                            // Find the leaf containing the smallest next possible key
    String printKey () {return ""+(key.i()-1);}                                                                         // Key to print
    String    title () {return "FindLeafForNextKey";}                                                                   // Title
   }

  private void FindBranchAndUpdateKey(Int Key)                                                                          // Find the branch in the tree that mentions the specified key. If such a branch exists update the key with the latest largest key in the sub tree, or remove this entry from the branch of the sub tree is empty
   {final Int p = root().dup();                                                                                         // Start at root

    new For(mnl())                                                                                                      // Step down from branch to branch
     {void body(Int Index, Bit Continue)
       {new If (checkType(p, BranchOrLeaf.branch))                                                                      // On a branch
         {void Then()
           {final Branch b = branch(p);                                                                                 // Current branch
            final Branch.StepDown d = b.new StepDown(Key);                                                              // Step down on key
            new If (d.eqKey)                                                                                            // Found the matching key
             {void Then()
               {final MaximumKey  m = new MaximumKey(d.node);                                                           // Maximum key in sub tree becomes the new key for this slot
                new RemoteExecution(b.at, computables(m.maxKey, d.slot, b.refNode))
                 {void remoteExecutionBody()
                   {new If (m.maxKey)                                                                                   // Maximum was found
                     {void Then() {b.setSlotAndKey   (d.slot.i(), b.keyIndex(d.slot.i()), m.maxKey.i());}               // Replace the existing key with the maximum of its sub tree in order to maintain the variant that the branch key is equal to the largest key in its sub tree
                      void Else() {b.deleteSlotAndKey(d.slot.i());}                                                     // There is no maximum key in the sub tree so the sub tree must be empty so we can delete it
                     };
                   }
                 };
               }
              void Else() {p.set(d.node); Continue.set();}                                                              // Step down to the next branch
             };
           }
         };
       }
     };
   }

  private final class MaximumKey                                                                                        // Maximum key under a specified branch
   {final  Int branch = new Int("branch index");                                                                        // Index of the branch containing the key if the key was found
    final Bint maxKey = new Bint("maximum key");                                                                        // Maximum key

    private MaximumKey (Int Branch)                                                                                     // Maximum key under a specified branch
     {branch.set(Branch);
      final Int p = branch.dup();                                                                                       // Start at branch

      new For(mnl())                                                                                                    // Step down from branch to branch
       {void body(Int Index, Bit Continue)
         {new If (isBranch(p))                                                                                          // On a branch
           {void Then()
             {final Int t = branch(p).top();                                                                            // Step through top towards maximum element
              p.set(t); Continue.set();                                                                                 // Step down through top to the next branch
             };
            void Else()                                                                                                 // We have arrived at a leaf - find the maximum element
             {final Leaf l = leaf(p);                                                                                   // On a leaf
              final Bint x = l.lastKey();                                                                               // Last key in leaf if there is one
              maxKey.copy(x);                                                                                           // Last key in leaf if there is one
             }
           };
         }
       };
     }

    public String toString ()                                                                                           // Print maximum key if it exists
     {return maxKey.valid().b() ? f("Branch: %2d,  maximum key: %2d\n", branch.i(), maxKey.ii()) :
                                  f("Branch: %2d is empty\n",           branch.i());
     }
   }

  private final class Path                                                                                              // Record the path from the root to the leaf that should contain a key
   {final Int          key = new  Int("key");                                                                           // Search key
    final Int         leaf = new  Int("leaf");                                                                          // Leaf that should contain the key
    final Int        start = new  Int("start").set(1);                                                                  // Current start position for entries in the path.  We leave some space at the front to insert the details of a split root branch if necessary
    final Int         step = new  Int("step");                                                                          // Current step in the path
    final Bint       split = new Bint("split");                                                                         // The splitting branch is the uppermost branch directly connected to the leaf by intervening full branches which will all have to be split from the top down to permit the splitting of a full leaf
    final Bint        over = new Bint("over");                                                                          // The splitting branch is the uppermost branch directly connected to the leaf by intervening full branches which will all have to be split from the top down to permit the splitting of a full leaf
    final Bit        eqKey = new  Bit("equal key");                                                                     // A branch has a key that is equal to the search key
    final Memory.Ref  path = mergePath.new Ref();                                                                       // Branches along path

    private Path(Int Key)                                                                                               // Locate the path to the leaf that should contain the key and lock all nodes from the root to the leaf
     {final Int p = root().dup();                                                                                       // Start at root
      final Bit valid = new Bit().clear();                                                                              // Whether a leaf was reached

      key .set(Key);                                                                                                    // Record search key
      step.set(start);                                                                                                  // Start recording entries in the path at this point beginning with the root
      mergePath.clear();                                                                                                // Clear the path
      eqKey    .clear();                                                                                                // Clear the equal key indicator to show that so far we have not encountered a branch entry containing the search key

      new For(mnl())                                                                                                    // Step down from branch to branch
       {void body(Int Index, Bit Continue)
         {new If (isLeaf(p))                                                                                            // On a leaf
           {void Then()
             {valid.set();                                                                                              // Reached a leaf
              leaf.set(p);                                                                                              // End the path on a leaf
             }
            void Else()                                                                                                 // On a branch
             {final Branch.StepDown d = branch(p).new StepDown(key);                                                    // Step down
              new If (d.eqKey) {void Then() {eqKey.set();}};                                                            // Stepped through a key equal to the search key
              putPath(step, p);                                                                                         // Record index of node along path
              step.inc();                                                                                               // Next step along the path
              p.set(d.node);                                                                                            // Step down
              Continue.set();                                                                                           // Continue search
             }
           };
         }
       };
      if (immediate() && !valid.b()) stop("Find fell off the end of tree after this many searches:", mnl());
     }

    private Int  getPath (Int Index)            {return path.getInt(Index);}                                            // Get an element from the path
    private void putPath (Int Index, Int Value) {       path.putInt(Index, Value);}                                     // Write an element into the path

    private void splitPoint ()                                                                                          // Locate the split point: the uppermost full branch directly connected to the leaf by intervening full branches which will have to be split from the top back down to the parent of the leaf to permit the splitting of a full leaf. The branches that are to be split will remain locked, the remainder will be unlocked.  The locked branches will be unlocked after splitting down or merging up has been completed.
     {final Int u = new Int();                                                                                          // Location of split point
      new For(start, step)                                                                                              // Step along the path from the current start position
       {void body(Int Index, Bit Continue)                                                                              // Step up from leaf to root
         {final Int p = step.Sub(Index).add(start).dec();                                                               // Position on path
          final Int b = getPath(p);                                                                                     // Branch index
          new If (branch(b).full())                                                                                     // On a full branch
           {void Then() {split.set(p); Continue.set();}                                                                 // Highest full branch so far that will need splitting
            void Else()                                                                                                 // The branch above the highest branch that needs splitting
             {over.set(p);                                                                                              // Branch over highest splitting branch
              new ForCount(start, p) {void body(Int Index) {freeLock(getPath(Index));}};                                // Unlock any branches above the over branch
             }
           };
         }
       };
     }

    private void splitDown ()                                                                                           // Split from the splitting top most splitting branch if such a branch exists
     {new If (split)                                                                                                    // The top most branch to split
       {void Then()
         {new If (getPath(split.i()).eq(0))                                                                             // Split the root branch
           {void Then()
             {final SplitRootBranch s = new SplitRootBranch();                                                          // Split the root branch
              final Branch b = s.root;                                                                                  // Root branch
              new If (key.le(s.splitKey))                                                                               // Update the path if the key to be inserted is less then the splitting key as the path will now go through the split out left branch
               {void Then() {putPath(start, s.left .at); s.right.unlockBranch();}                                       // Step through left node which is known to exist because we just inserted it. Unlock the right branch as we are going through the left branch
                void Else() {putPath(start, s.right.at); s.left .unlockBranch();}                                       // Divert through first element of root now that it has been split. Free the left branch as we are going through the right branch
               };

              start.dec(); putPath(start, s.root.at);                                                                   // Add the root back to the path after addressing a path element in which to record the root
              split.set(split.i().inc());                                                                               // Step up over split root which no longer needs splitting
             }
           };
          new ForCount(split.i(), step)                                                                                 // Split full branches which are not the root in descending order so that there is always enough room in the parent branch to accept the splitting key
           {void body(Int Index)
             {final Branch r = branch(getPath(Index.Dec()));                                                            // Parent branch whose child should be split
              final Branch c = branch(getPath(Index)      );                                                            // Child branch that should be split
              final Branch.StepDown d = r.new StepDown(key);                                                            // Step down
              final Branch l = branch();                                                                                // Create a new branch to split into
              final Int   sk = c.splitLeft(l);                                                                          // Splitting key

              r.insert(sk, l.at, d.slot);                                                                               // Insert split out branch just below the key in this slot

              new If (key.le(sk))                                                                                       // Update the path if the key to be inserted is less then the splitting key as the path will now go through the split out left branch
               {void Then() {putPath(Index, l.at); c.unlockBranch();}                                                   // Update path with diversion through left branch  so we can unlock right branch
                void Else() {                      l.unlockBranch();}                                                   // Continue down right path so we can unlock the left node
               };
             }
           };
         }
       };
     }

    private void mergeUp ()                                                                                             // Merge up from the leaf to the splitting point
     {final Leaf l = leaf(leaf);                                                                                        // Start at the leaf

      new If (l.empty())                                                                                                // Leaf is now empty and so can be removed along with its empty parents from the tree
       {void Then()
         {final Int q = new Int("q").set(leaf);                                                                         // Last child
          new For(mnl())                                                                                                // Back up along path
           {void body(Int Index, Bit Continue)
             {final Int    B = getPath(step.Dec());                                                                     // Parent branch node index
              final Branch b = branch(B);                                                                               // Parent branch
              final Int    t = b.top();                                                                                 // Top of remote branch
              new If (t.eq(q))                                                                                          // Child is the top of its parent
               {void Then()
                 {new If (b.empty())                                                                                   // Body of parent is now empty and top refers to an empty leaf or branch so the parent branch can be removed as well
                   {void Then()
                     {free(q);                                                                                          // Free the empty child
                      q.set(B);                                                                                         // Child is a branch made empty by removal of top child
                      Continue.set();                                                                                   // Continue up until we get to the top or find a parent with an uppermost child in its body
                     }
                    void Else() {b.moveLastChildInBodyOfParentToTop(); free(q);}                                        // Move last child in body of parent to top
                   };
                  step.dec();                                                                                           // Path is now shorter
                 }
                void Else()
                 {b.stepDownAndDeleteRemote(key);                                                                       // The empty stalk terminates in the body of a branch so we can remove it
                  free(q);                                                                                              // Free the empty child
//                free(l);
                 }
               };
             }
           };
         }
       };

      final Merge m = new Merge();                                                                                      // Merge request
      new For(start, step)                                                                                              // Start at branch immediately above the leaf and work upwards
       {void body(Int Index, Bit Continue)
         {final Int             i = step.Sub(Index).add(start).dec();                                                   // Index of parent branch that contains the split siblings
          final Branch          p = branch(getPath(i));                                                                 // Parent branch containing split children
          final Branch.StepDown d = p.new StepDown(key);                                                                // Locate key slot
          new ForCount(new Int(4))                                                                                      // Try each merge possibility in turn
           {void body(Int Index)
             {new If (Index.eq(0)) {void Then() {mergeLeftLeft(  p, d.slot, m);}};
              new If (Index.eq(1)) {void Then() {mergeRightRight(p, d.slot, m);}};
              new If (Index.eq(2)) {void Then() {mergeLeft(      p, d.slot, m);}};
              new If (Index.eq(3)) {void Then() {mergeRight(     p, d.slot, m);}};
              new If (m.valid)                                                                                          // Perform merge if possible
               {void Then()
                 {mergeLeftIntoRightSibling(p, m.L, m.R, m.l, m.r);
                 }
               };
             }
           };
          new If (over) {void Then() {Continue.set(i.ge(over.i()));} void Else() {Continue.set();}};                    // Continue if any branches remain to be split, either because we have not yet reached the root (when all branches need splitting) or because we have not yet reached the parent of the last branch requiring a split.
         }
       };

      squashRoot();                                                                                                     // Reduce the height of the tree if possible
     }

    String printPath ()                                                                                                 // Print the path
     {immediateModeCheck();
      final StringBuilder s = new StringBuilder("Path:\n");

      s.append("key      : "+key  +"\n");                                                                               // Search key
      s.append("leaf     : "+leaf +"\n");                                                                               // Leaf that should contain the key
      s.append("start    : "+start+"\n");                                                                               // Current start position for entries in the path.  We leave some space at the front to insert the details of a split root branch if necessary
      s.append("step     : "+step +"\n");                                                                               // Current step in the path
      s.append("split    : "+split+"\n");                                                                               // The splitting branch is the uppermost branch directly connected to the leaf by intervening full branches which will all have to be split from the top down to permit the splitting of a full leaf
      s.append("over     : "+over +"\n");                                                                               // The splitting branch is the uppermost branch directly connected to the leaf by intervening full branches which will all have to be split from the top down to permit the splitting of a full leaf
      s.append("equal key: "+eqKey+"\n");                                                                               // A branch has a key that is equal to the search key

      s.append("Step  Node\n");                                                                                         // Steps along the path
      new ForCount(start, step)
       {void body(Int Index)
         {s.append(f("%4d  %4d\n", Index.i(), getPath(Index).i()));
         }
       };

      s.append(" "+leaf+" "+split+"\n");
      return ""+s;
     }
   }

  private void squashRoot ()                                                                                            // Reduce the height of the tree  by squashing the root down if the body of the root branch is empty
   {final Branch R = branch(root());                                                                                    // Its a branch because this method gets called after splitting a leaf to make room for a new key,data pair to be inserted

    final Bint T = new Bint("Top");
    new RemoteExecution(root(), computables(R.refNode), T)
     {void remoteExecutionBody()
       {new If (R.empty())                                                                                              // Body of root branch is empty
         {void Then()
           {T.set(R.top());                                                                                             // Top of root branch with empty body
           }
         };
       }
     };

    new If (T)                                                                                                          // Reduce the height of the tree if the body of the root branch is now empty
     {void Then()
       {final Int t = T.i();                                                                                            // Top of empty root branch
        new If (isLeaf(t))                                                                                              // Root has leaves for children
         {void Then()
           {final Leaf L = makeLeaf(root());                                                                            // Make the root into a leaf
            final Leaf l = leaf(t);                                                                                     // Top as a leaf
            L.copy(l);                                                                                                  // Copy top into root decreasing height of tree
            free(l);                                                                                                    // Free top as no longer needed
           }
          void Else()                                                                                                   // Root has branches for children
           {final Branch b = branch(t);                                                                                 // Top as a branch
            R.copy(b);                                                                                                  // Copy top into root
            free(b);                                                                                                    // Free top as no longer needed
           }
         };
        heightDec();                                                                                                    // Decrease the height of the tree
       }
     };
    freeLock(root());
   }

//D1 Public Methods                                                                                                     // Public methods for find, insert, delete etc.

  public Bint find (Int Key)                                                                                            // Find the data associated with the specified key in the tree
   {final FindLeafForKey   l = new FindLeafForKey(Key);                                                                 // Find leaf that should contain the key
    final Leaf             L = leaf(l.leaf);                                                                            // Load leaf
    final Leaf.FindLeafKey f = L.new FindLeafKey(Key);                                                                  // Search for key in leaf
    final Bint          data = new Bint();                                                                              // Data associated with key if the key is present in the tree
    new If (f.slot) {void Then() {data.set(f.data); freeAllLocksExcept(l.leaf);} void Else() {freeAllLocks();}};        // Free all the locks unless the find succeeded in which case all except the leaf containing the key
    return data;                                                                                                        // Will be set to invalid unless the key was found in which case it will contain the data associated with the key
   }

  public void insert (Int Key, Int Data)                                                                                // Insert a key, data pair into the tree
   {new If (isRootLeaf())
     {void Then()                                                                                                       // New right hand leaf
       {final Leaf             R = leaf(root());                                                                        // Try to insert key into root leaf
        final Leaf.FindLeafKey f = R.new FindLeafKey(Key);                                                              // Perhaps the key is already present in the leaf root tree
        new If (f.slot)                                                                                                 // Key exists in leaf root
         {void Then() {f.setData(Data);}                                                                                // Update data associated with key via the indexing slot
          void Else()                                                                                                   // The key does not exist in the root leaf
           {new If (R.full())                                                                                           // Is the leaf full
             {void Then()                                                                                               // Split the root leaf to make room for  the new key
               {final Leaf l = leaf(), r = leaf();                                                                      // Child leaves of root branch
                l.copy(R);                                                                                              // Duplicate the root
                final Int    k = l.splitRight(r);                                                                       // Split the root leaf in two at the indicated key
                final Branch b = makeBranch(root());                                                                    // Make the root into a branch
                b.insert(k, l.at);                                                                                      // Insert the left leaf
                b.top(r.at);                                                                                            // The right leaf becomes top of the root branch

                final Int i = new Int("Leaf to insert");                                                                // The leaf to insert into
                final Int u = new Int("Leaf to unlock");                                                                // The leaf to unlock

                new If (Key.le(k))                                                                                      // Insert the key in the left leaf if it less than the splitting key
                 {void Then() {i.set(l.at); u.set(r.at);}                                                               // Insert key in the left leaf and unlock the right leaf as it is no longer part of the path to the key
                  void Else() {i.set(r.at); u.set(l.at);}                                                               // Insert key in the right leaf and unlock the left leaf as it is no longer part of the path to the key
                 };

                leaf(i).insert(Key, Data); leaf(u).unlockLeaf();                                                        // Insert and unlock

                b.level(One);                                                                                           // Level of a root branch made by splitting a leaf
                b.unlockBranch();                                                                                       // Unlock the root as we have moved to a leaf and the root is a major source of lock contention
                heightInc();                                                                                            // The tree is now one level higher as we have split the root leaf
               }
              void Else()                                                                                               // Root is a non full leaf that does not contain the key
               {R.insert(Key, Data);                                                                                    // Insert in non full leaf that does not contain the key
               }
             };
            countInc();                                                                                                 // Count inserted key
           }
         };
       }
      void Else()                                                                                                       // The root is a branch
       {final FindLeafForKey   f = new FindLeafForKey(Key);                                                             // Find the leaf for the key
        final Leaf             l = leaf(f.leaf);                                                                        // Leaf that should contain the key
        final Leaf.FindLeafKey F = l.new FindLeafKey(Key);                                                              // Perhaps the key is already present in the leaf
        new If (F.slot)                                                                                                 // Key exists in full leaf
         {void Then()
           {F.setData(Data);                                                                                            // Update data associated with key indexed by the found slot
           }
          void Else()                                                                                                   // Key is not present in the leaf
           {new If (l.full())                                                                                           // The target leaf is full
             {void Then() {insertFullLeaf(Key, Data);}                                                                  // Insert into a tree known to have a branch at the root and probably still has a full target leaf for the key
              void Else() {l.insert(Key, Data);}                                                                        // Insert a new key into a non full leaf
             };
            countInc();                                                                                                 // Count inserted key
           }
         };
       }
     };
   }

  private void insertFullLeaf(Int Key, Int Data)                                                                        // Insert a key, data pair into the tree when it is known that the root is a branch, that the target leaf is full and that the key does not exist in the leaf
   {final Path p = new Path(Key);                                                                                       // Path from root to full leaf
    p.splitPoint();                                                                                                     // The lowest branch in the tree that is full and has a non full parent
    p.splitDown();                                                                                                      // Split the branches down to the leaf as they are all full

    final Int    L = p.step.Dec();                                                                                      // Last step along path
    final Branch P = branch(p.getPath(L));                                                                              // Parent branch of full leaf
    final Leaf   r = leaf(p.leaf        );                                                                              // The full leaf into which the key should be inserted
    final Leaf   l = leaf();                                                                                            // New leaf
    final Int   sk = r.splitLeft(l);                                                                                    // Split the full leaf into the new leaf

    final Branch.StepDown d = P.new StepDown(Key);                                                                      // Step down from parent of last full branch in path

//  final Bint s = new Bint();                                                                                          // Record the slot through which we are stepping from the parent of the last full branch in the path
//  new If (d.slot) {void Then() {s.copy(d.slot);}};                                                                    // If the leaf was reached by stepping through top then insert the new left leaf high

    P.insert(sk, l.at, d.slot);                                                                                              // Insert new left leaf below the key in the indicated slot

    final Int i = new Int("Leaf to insert");                                                                            // The leaf to insert into
    final Int u = new Int("Leaf to unlock");                                                                            // The leaf to unlock

    new If (Key.le(sk))                                                                                                 // Insert the key in the left leaf if it less than the splitting key
     {void Then() {i.set(l.at); u.set(r.at);}                                                                           // Insert key in the left leaf and unlock the right leaf as it is no longer part of the path to the key
      void Else() {i.set(r.at); u.set(l.at);}                                                                           // Insert key in the right leaf and unlock the left leaf as it is no longer part of the path to the key
     };

    leaf(i).insert(Key, Data); leaf(u).unlockLeaf();                                                                    // Insert and unlock

    p.mergeUp();                                                                                                        // Merge nodes on either side of the path going up from the leaf to towards the root

    freeAllLocksExcept(i);                                                                                              // Free all memory areas except the leaf inserted into
   }

  public Bint delete (Int Key)                                                                                          // Delete a key from the tree and return the associated data if the key was present in the tree
   {final Bint data = new Bint("data");                                                                                 // Data associated with key if the key is present in the tree

    new If (isRootLeaf())
     {void Then()                                                                                                       // The root is a leaf
       {final Leaf             R = leaf(root());                                                                        // Load root
        final Leaf.FindLeafKey f = R.new FindLeafKey(Key);                                                              // Search for key in root
        new If (f.slot)                                                                                                 // Found the slot containing the data
         {void Then()                                                                                                   // Key exists in leaf
           {data.set(f.data);                                                                                           // Data associated with key
            f.deleteKey();                                                                                              // Remove key from root leaf comprising tree
            countDec();                                                                                                 // Count deleted key
           }
         };
       }
      void Else()                                                                                                       // The root is a branch
       {final Path             p = new Path(Key);                                                                       // Path to leaf that should contain key
        final Leaf             l = leaf(p.leaf);                                                                        // Containing leaf
        final Leaf.FindLeafKey f = l.new FindLeafKey(Key);                                                              // Search for key in root
        new If (f.slot)                                                                                                 // Found the slot containing the key
         {void Then()                                                                                                   // Key exists in leaf
           {data.set(f.data);                                                                                           // Data associated with key
            f.deleteKey();                                                                                              // Remove key from leaf in tree tree
            p.mergeUp();                                                                                                // Merge leaf and nodes above
            countDec();                                                                                                 // Count deleted key
            new If (p.eqKey) {void Then() {FindBranchAndUpdateKey(Key);}};                                              // If the key being deleted was present in a branch we should find it and replace it with the new maximum key under the key being deleted to maintain the invariant that the key in the branch is equal to the maximum key in the tree below
           }
         };
       }
     };
    freeAllLocks();                                                                                                     // Free all locks acquired during delete
    return data;                                                                                                        // Data associated with key if valid else no such key
   }

//D1 Split and Merge                                                                                                    // Split and merge nodes in the tree

//D2 Split                                                                                                              // Split nodes in the tree to make the tree wider

  private class SplitRootBranch                                                                                         // Split the root branch of the tree
   {final Branch root;                                                                                                  // The root branch
    final Branch left;                                                                                                  // The left branch of the split
    final Branch right;                                                                                                 // The left branch of the split
    final Int    splitKey;                                                                                              // The key at which the branch was split

    SplitRootBranch ()                                                                                                  // Split the root assuming that it is a branch
     {final Branch R = root = branch(root());                                                                           // The root
      if (immediate() && isRootLeaf()   .b()) stop("Cannot split the root as a branch because it is not a branch");     // Check that it is a branch
      if (immediate() && R.full().Flip().b()) stop("Cannot split the root because it is not full");                     // Check that the root is full

      final Branch l = left  = branch();                                                                                // New left branch
      final Branch r = right = branch();                                                                                // New right branch
      l.copy(R);                                                                                                        // Copy the root into the left branch

      final Int    k = splitKey = l.splitRight(r);                                                                      // Splitting key
      R.clear();                                                                                                        // Clear the root
      makeBranch(R.at);                                                                                                 // Mark the root as a branch

      R.insertEmpty(k, l.at);                                                                                           // Insert the left branch below the splitting key
      R.top(r.at);                                                                                                      // Insert right as top of root

      R.level(l.level().inc());                                                                                         // Level of root is no one more than that of the branches below
      heightInc();                                                                                                      // Increase height of tree
     }
   }

//D2 Merge                                                                                                              // Merge nodes in the tree to make the tree narrower

  private class Merge                                                                                                   // Merge parameter list
   {Bint     L = new Bint("Merge.L");                                                                                   // Left slot within parent or top if not defined
    Bint     R = new Bint("Merge.R");                                                                                   // Right slot within parent or top if not defined
    Int      l = new  Int("Merge.l");                                                                                   // Index of left child
    Int      r = new  Int("Merge.r");                                                                                   // Index of right child
    Bit  valid = new  Bit("Merge.valid");                                                                               // Whether right lock can be released
    void set(Bint L, Bint R, Int l, Int r)                                                                              // Set a parameter list
     {valid.set();
      this.L.copy(L);                                                                                                   // Left slot within parent or top if not defined
      this.R.copy(R);                                                                                                   // Right slot within parent or top if not defined
      this.l.set(l);                                                                                                    // Index of left child
      this.r.set(r);                                                                                                    // Index of right child
     }
    void clear()                                                                                                        // Set a parameter list
     {valid.clear();
      L.set(Zero);                                                                                                      // Left slot within parent or top if not defined
      R.set(Zero);                                                                                                      // Right slot within parent or top if not defined
      l.set(0);                                                                                                         // Index of left child
      r.set(0);                                                                                                         // Index of right child
     }
   }

  private void mergeLeftLeafIntoRightSibling (Branch Parent, Int LeftSlot, Leaf Left, Leaf Right)                       // Merge the specified left leaf sibling into its right sibling if possible.  The left sibling is specified by the index of its slot in the specified parent, the right by a leaf description
   {new If (Right.mergeLeft(Left))                                                                                      // Successfully merged
     {void Then()                                                                                                       // Remove left sibling leaf from parent and free
       {Parent.deleteSlotRemote(LeftSlot);                                                                                    // Remove leaf leaf from parent
        free(Left);                                                                                                     // Free leaf
       }
     };
   }

  private void mergeLeftBranchIntoRightSibling (Branch Parent, Int LeftSlot, Branch Left, Branch Right)                 // Merge the specified left branch sibling into its right sibling if possible separating them with the specified splitting key.  The left sibling is specified by the index of its slot in the specified parent, the right by a leaf description
   {final Int k = new Int("k");                                                                                         // The parent key for the left sibling
    new RemoteExecution(new Int(Parent.at), computables(LeftSlot, Parent.refNode), k)
     {void remoteExecutionBody()
       {k.set(Parent.keyValue(LeftSlot));
       }
     };

    new If (Right.mergeLeft(Left, k))                                                                                   // Successfully merged
     {void Then()                                                                                                       // Remove left sibling branch from parent and free
       {Parent.deleteSlotRemote(LeftSlot);                                                                                    // Remove left sibling branch from parent
        free(Left);                                                                                                     // Free removed left branch sibling
       }
     };
   }

  private void mergeLeftIntoRightSibling (Branch Parent, Bint LeftSlot, Bint RightSlot, Int Left, Int Right)            // Merge the specified left sibling into its right sibling if possible.  The left sibling is specified by the index of its slot in the specified parent
   {final Branch P = Parent;
    new If (isLeaf(Left))                                                                                               // Parent has leaves for children - check the type of the left child rather than top as we would have to lock and unlock top while left is already locked
     {void Then()                                                                                                       // Merge leaves
       {final Leaf l = leaf(Left );
        final Leaf r = leaf(Right);
        mergeLeftLeafIntoRightSibling(P, LeftSlot.i(), l, r);
       }
      void Else()                                                                                                       // Merge branches
       {final Branch l = branch(Left );
        final Branch r = branch(Right);
        mergeLeftBranchIntoRightSibling(P, LeftSlot.i(), l, r);
       }
     };
   }

//D3 Merge Left                                                                                                         // Merge single and double left

  private Int  stepDownAt (Branch Parent, Int Slot) {return Parent.data(Parent.keyIndex(Slot));}                        // Step down through a slot
  private Int stepDownTop (Branch Parent)           {return Parent.top();}                                              // Step down through top

  private void recordMerge (Branch Parent, Bint L, Bint R, Merge Merge)                                                 // Record the merge pair whose left slot is the valid L and whose right slot is R, where an invalid R means top.  Ensure that both nodes in the merge are locked
   {final Int l = stepDownAt(Parent, L.i());                                                                            // Index of left child for merge
    final Int r = new Int("r");                                                                                         // Index of right child for merge
    new If (R)
     {void Then() {r.set(stepDownAt(Parent, R.i()));}                                                                   // Right child is in the body of the parent
      void Else() {r.set(stepDownTop(Parent));}                                                                         // Right child is top of the parent
     };
    Merge.set(L, R, l, r);
   }

  private void mergeLeft (Branch Parent, Bint Pos, Merge Merge)                                                         // Merge into the specified sibling, referenced as a slot, from its left hand sibling and remove the left hand sibling if this is possible. The specified position is the slot number of the key relative to which to merge. If the specified position is invalid top is assumed.  Ensure that both nodes in the merge are locked
   {new RemoteExecution(Parent.at, computables(Pos, Parent.refNode), Merge.valid, Merge.L, Merge.R, Merge.l, Merge.r)
     {void remoteExecutionBody()
       {final Bint   L = new Bint();                                                                                    // Left child slot
        Merge.clear();

        new If (Pos)                                                                                                    // Merging relative to top
         {void Then() {L.copy(Parent.prevSlot(Pos.i()));}                                                               // There might be a previous sibling to the left from a child in the body of the parent
          void Else() {L.copy(Parent.lastSlot());}                                                                      // There might be a child in the body of the parent to merge with top
         };

        new If (L) {void Then() {recordMerge(Parent, L, Pos, Merge);}};                                                 // A left child exists
       }
     };
   }

  private void mergeLeftLeft (Branch Parent, Bint Pos, Merge Merge)                                                     // Merge into the left hand sibling of the specified sibling from the left hand sibling of the left hand sibling of the specified sibling if this is possible. The specified position is the slot number of the key relative to which to merge. If the specified position is invalid top is assumed.  Ensure that both nodes in the merge are locked
   {new RemoteExecution(Parent.at, computables(Pos, Parent.refNode), Merge.valid, Merge.L, Merge.R, Merge.l, Merge.r)
     {void remoteExecutionBody()
       {final Bint R = new Bint();                                                                                      // Right child of merge
        Merge.clear();
        new If (Pos)                                                                                                    // Merging relative to top
         {void Then() {R.copy(Parent.prevSlot(Pos.i()));}                                                               // Merge entirely within body of parent
          void Else() {R.copy(Parent.lastSlot());}                                                                      // Left once from top
         };

        new If (R)                                                                                                      // There is a right child for the merge
         {void Then()
           {final Bint L = Parent.prevSlot(R.i());                                                                      // Left of right child
            new If (L) {void Then() {recordMerge(Parent, L, R, Merge);}};                                               // There is a left position
           }
         };
       }
     };
   }

//D3 Merge Right                                                                                                        // Merge single and double right

  private void mergeRight (Branch Parent, Bint Pos, Merge Merge)                                                        // Merge the specified sibling into its right hand sibling if this is possible. The specified position is the slot number of the key relative to which to merge. Ensure that both nodes in the merge are locked
   {new RemoteExecution(Parent.at, computables(Pos, Parent.refNode), Merge.valid, Merge.L, Merge.R, Merge.l, Merge.r)
     {void remoteExecutionBody()
       {Merge.clear();
        new If (Pos) {void Then() {recordMerge(Parent, Pos, Parent.nextSlot(Pos.i()), Merge);}};                        // Not top
       }
     };
   }

  private void mergeRightRight (Branch Parent, Bint Pos, Merge Merge)                                                   // Merge the right hand sibling of the specified sibling with the right hand sibling of the right hand sibling if this is possible. The specified position is the slot number of the key relative to which to merge. Ensure that both nodes in the merge are locked
   {new RemoteExecution(Parent.at, computables(Pos, Parent.refNode), Merge.valid, Merge.L, Merge.R, Merge.l, Merge.r)
     {void remoteExecutionBody()
       {final Bint L = new Bint();                                                                                      // Left child of merge
        Merge.clear();

        new If (Pos) {void Then() {L.copy(Parent.nextSlot(Pos.i()));}};                                                 // Not on top so there is something on the right
        new If (L)   {void Then() {recordMerge(Parent, L, Parent.nextSlot(L.i()), Merge);}};                            // Left hand node is not top so we can find the right hand node of the merge
       }
     };
   }

//D1 Traverse                                                                                                           // Traverse teh tree in order to print it

//                                                         16                                                                |
//                                                         (0)                                                               |
//                                                         [9,2]                                                             |
//        4             8                12                                20               24              28               |
//        (9,0,2)       (9,0,2)          (9,0,2)                           (6,0)            (6,0)           (6,0)            |
//        [3,0]         [4,2]            [7,4]                             [10,0]           [5,2]           [12,4]           |
// 1,2,3,4       5,6,7,8       9,10,11,12       13,14,15,16     17,18,19,20      21,22,23,24     25,26,27,28      29,30,31,32|
// (3,9,0)       (4,9,2)       (7,9,4)          (8,9)           (10,6,0)         (5,6,2)         (12,6,4)         (2,6)      |

  class TraverseTree                                                                                                    // Traverse the tree in order by maintaining a stack of outstanding actions
   {Slots slots(int Index, int Keys)                                                                                    // Slots for a node by index - the slots are always located starting at the second memory unit of the node
     {final int p = Index * build.nodeSize+1;
      return new Slots(new Slots.Build().numberOfKeys(Keys).memory(refNodes.step(p)).parent(program()));
     }

    boolean isLeaf (int Index)                                                                                          // Whether the indexed node is a leaf or not
     {final int p = Index * build.nodeSize;
      final int rootType = refNodes.getInt(p);
      return rootType == BranchOrLeaf.leaf.value;
     }

    void traverse (int Index, int Parent, int Depth)                                                                    // Traverse the branch at the indicated index
     {final Slots      s = slots(Index, maxBranchSize);                                                                 // Slots for branch
      final Memory.Ref N = refNodes.step(Index*build.nodeSize + 1 + s.build.size());                                    // Array of child nodes
      final int        t = refNodes.step(Index*build.nodeSize + build.branch.branchMemoryPositions.posTop  ).getInt(0); // Top reference
      final int        v = refNodes.step(Index*build.nodeSize + build.branch.branchMemoryPositions.posLevel).getInt(0); // Level of branch
      int           keys = 0;                                                                                           // Number of keys on branch
      if (isLeaf(t))
       {for(int i = 0; i < maxBranchSize*2; ++i)                                                                        // Each leaf
         {if (s.getSlotToKeysInUse(i))
           {final int k = s.getSlotToKeyValue(i);
            final int n = s.getSlotToKeyIndex(i);
            final int l = N.getInt(n);
            pLeaf(l, Depth+1, Index, i);
            branchSlot(keys++, Index, Depth, v, Parent, i, k, l);                                                       // Print the connection back to the parent node.
           }
         }
        branchTop(keys, t, Depth);
        pLeaf(t, Depth+1, Index, -1);
       }
      else
       {for(int i = 0; i < maxBranchSize*2; ++i)                                                                        // Each sub branch
         {if (s.getSlotToKeysInUse(i))                                                                                  // Slot in use
           {final int k = s.getSlotToKeyValue(i);                                                                       // Key in slot
            final int n = s.getSlotToKeyIndex(i);                                                                       // Index of data associated with key
            final int c = N.getInt(n);                                                                                  // Child branch or leaf
            if (Depth <= maximumNumberOfLevels) traverse(c, Index, Depth+1);                                            // Terminate large traverses perhaps produced in error

            branchSlot(keys++, Index, Depth, v, Parent, i, k, c);
           }
         }
        branchTop(keys, t, Depth);
        if (Depth <= maximumNumberOfLevels) traverse (t, Index, Depth+1);
       }
     }

    TraverseTree ()                                                                                                     // Traverse the tree visiting each leaf and branch in order
     {immediateModeCheck();
      final boolean isLeaf = isLeaf(0);                                                                                 // Root already locked so we can check its status immediately

      if (isLeaf) pLeaf    (0, 0, 0, 0);
      else        traverse (0, 0, 0);
     }

    void pLeaf (int Index, int Depth, int Parent, int ParentSlot)                                                       // Process a leaf
     {final Slots         slots = slots(Index, maxLeafSize);
      final Stack<Integer> keys = new Stack<>();
      for(int i = 0; i < maxLeafSize*2; ++i) if (slots.getSlotToKeysInUse(i)) keys.push(slots.getSlotToKeyValue(i));
      leaf(Index, Depth, Parent, ParentSlot, keys);                                                                     // Free the temporary lock we acquired to print this leaf
     }

    void leaf (      int Index, int Depth, int Parent, int Slot, Stack<Integer> Keys)                                   // Print a leaf
     {say("LLLL", "Index", Index, "Depth", Depth, "Parent", Parent, "Slot", Slot, "Keys", Keys, slots(Index, maxLeafSize));
     }

    void branchSlot (int K, int Index, int Depth, int Level, int Parent, int Slot, int Key, int Child)                  // Process branch slot by printing the tree to the left of the slot and then the slot
     {say("BBBB", "Key", K, "Index", Index, "Depth", Depth, "Level", Level, "Parent", Parent, "Slot", Slot, "Key",  Key, "Child", Child, slots(Index, maxBranchSize));
     }

    void branchTop (int Keys, int Index, int Depth)                                                                     // Process branch top by printing its sub tree to the right
     {say("TTTT", "Keys", Keys,  "Index", Index, "Depth", Depth);
     }
   }

  void check (StringBuilder A, String B) {Test.ok(""+A, B);}

//                                                          16  br slot key                                                 |
//                                                          (0) br index                                                    |
//                                                          [9,2]2 child index, parent slot, level                          |
//         4             8                12                                20              24              28              |
//         (9,0,2)       (9,0,2)          (9,0,2)                           (6,0)           (6,0)           (6,0)           |
//         [12,0]1       [5,2]1           [10,4]1                           [7,0]1          [4,2]1          [3,4]1          |
// 1,2,3,4        5,6,7,8       9,10,11,12       13,14,15,16     17,18,19,20     21,22,23,24     25,26,27,28     29,30,31,32|
// (12,9,0)       (5,9,2)       (10,9,4)         (8,9)           (7,6,0)         (4,6,2)         (3,6,4)         (2,6)      |

  final class Print                                                                                                     // Print the tree
   {final Stack<StringBuilder> P = new Stack<>();

    Print (boolean Context)                                                                                             // Print the tree optionally supplying the context of each branch and leaf
     {new TraverseTree()
       {@Override void leaf(int Index, int Depth, int Parent, int Slot, Stack<Integer> Keys)                            // Process a leaf
         {final StringJoiner k = new StringJoiner(",");
          for(Integer i: Keys) k.add(""+i);
          final int d = Depth * linesToPrintABranch;                                                                    // Line in output
          if (Context)                                                                                                  // Print relationships with surrounding nodes
           {pad(d+2);                                                                                                   // Pad the output area so that all the lines have the same length
            P.elementAt(d).append(""+k);                                                                                // Write first line
            if (Depth > 0)                                                                                              // Parent details if not root
             {final StringBuilder t = P.elementAt(d+1);
              if (Slot == -1) t.append("("+Index+","+Parent+")"); else t.append("("+Index+","+Parent+","+Slot+")");     // Format second line
             }
           }
          else                                                                                                          // Keys without connections to surrounding nodes
           {pad(d+1);
            P.elementAt(d).append(""+k);
           }
         }

        @Override void branchSlot                                                                                       // Print keys of branch and optionally the details of the parent and the children of this branch
         (int K, int Index, int Depth, int Level, int Parent, int Slot, int Key, int Child)
         {final int d = Depth * linesToPrintABranch, ll = d + linesToPrintABranch - 1;                                  // Last line for branch print block
          if (Context)                                                                                                  // Print relationships with surrounding nodes
           {pad(ll);                                                                                                   // Pad the output area so that all the lines have the same length
            P.elementAt(d).append(f("%04d", Key));                                                                      // Write key into output area
            if (Depth == 0) P.elementAt(d+1).append("("+Index+","+Slot+")");                                            // Format second line for a root
            else P.elementAt(d+1).append("("+Index+","+Parent+","+Slot+")");                                            // Format second line for a non root branch showing the parent of the branch and the slot in the parent this branch came from
            P.elementAt(d+3).append("["+Child+","+Slot+"]"+Level);                                                      // Format third line
           }
          else                                                                                                          // Keys without connections to surrounding nodes
           {pad(ll);
            P.elementAt(d).append(f("%04d", Key));
           }
         }

        @Override void branchTop(int Keys, int Index, int Depth)                                                        // Print node referenced by top
         {if (Context)
           {final int d = Depth * linesToPrintABranch, ll = d + linesToPrintABranch - 1;                                  // Last line for branch print block
            pad(ll);                                                                                                    // Pad the output area so that all the lines have the same length
            P.elementAt(d+1).append(" "+Index);                                                                         // Add index of top to slot second line
           }
         }
       };
     }

    private void pad (int level)                                                                                        // Pad the strings at each level of the tree so we have a vertical face to continue with - a bit like Marc Brunel's tunneling shield
     {for (int i = P.size(); i < level; ++i) P.push(clearStringBuilder(new StringBuilder()));                           // Make sure we have a full deck of strings
      int m = 0;                                                                                                        // Maximum length
      for (StringBuilder s : P) m = m < s.length() ? s.length() : m;                                                    // Find maximum length
      for (StringBuilder s : P) if (s.length() < m) s.append(" ".repeat(m - s.length()));                               // Pad each string to the length of the longest string
     }

    private StringBuilder printCollapsed ()                                                                             // Collapse horizontal representation into a string
     {final StringBuilder t = new StringBuilder();                                                                      // Print the lines of the tree that are not blank
      pad(0);
      for  (StringBuilder s : P)
       {final String l = ""+s;
        if (!l.isBlank()) t.append(l+"|\n");
       }
      return t;
     }
   }

  StringBuilder printTree () {var s = new Print(true) .printCollapsed(); return s;}                                     // Print the keys in the tree and the connections between the nodes in the tree
  StringBuilder showTree ()  {var s = new Print(false).printCollapsed(); return s;}                                     // Print the keys in the tree

//D1 Save and reload                                                                                                    // Save a tree running in immediate mode or delayed mode to a file and then restore it as a tree executing in immediate mode to enable diagnostics to be performed on the tree more easily in immediate mode rather than in the more stringent delayed mode.

  void dumpMainMemory (String File) {dumpMainMemory(File, null);}                                                       // Write main memory memory into a file
  void dumpMainMemory (String File, Int FileNo)                                                                         // Write main memory memory into an indexed file
   {final int[]m = mainMemory.units;
    final int  N = m.length;
    final Bint fileNo = new Bint("fileNo");
    if (FileNo != null) fileNo.set(FileNo);

    class Out
     {final DataOutputStream out;

      Out() throws IOException
       {final java.nio.file.Path p = java.nio.file.Path.of(File+(fileNo.valid().b() ? ""+fileNo.ii() : ""));
        final OpenOption []      o = {StandardOpenOption.CREATE, StandardOpenOption.APPEND};
        out = new DataOutputStream(Files.newOutputStream(p, o));
       }
     }

    class Put
     {Put(int Area, Int Index, String Title)
       {new RemoteExecution(new Int(Area), computables(fileNo, Index))
         {void remoteExecutionBody()
           {new I()
             {void a()
               {try (DataOutputStream out = new Out().out)
                 {out.writeInt(m[Index.i()]);
                 }
                catch(Exception E) {stop("Unable to write", Title, "count to file:", File,  E, traceBack(E));}
               }
              boolean trace() {return false;}
             };
           }
         };
       }
     }

    if (clientServerMode)                                                                                               // In client server mode we have to go to each server in turn to write the memory it controls
     {new I()
       {void a()
         {makePath(fpx(File));
          deleteFile(File);
          try (DataOutputStream out = new Out().out)
           {out.writeInt(N);                                                                                            // File length
           }
          catch(Exception E) {stop("Unable to write memory length to file:", File,  E, traceBack(E));}
         }
        boolean trace() {return false;}
       };

      for(int i = 0; i < numberOfNodes; ++i)                                                                            // Nodes
       {final int I = i;
        new RemoteExecution(new Int(i), computables(fileNo))
         {void remoteExecutionBody()
           {new I()
             {void a()
               {try (DataOutputStream out = new Out().out)
                 {for(int j = 0; j < nodeSize; ++j) out.writeInt(m[I*nodeSize+j]);
                 }
                catch(Exception E) {stop("Unable to write memory from area:", I, "to file:", File,  E, traceBack(E));}
               }
              boolean trace() {return false;}
             };
           }
         };
       }

      new RemoteExecution(usedChainAreaInt, computables(fileNo, refUsedChain.base))
       {void remoteExecutionBody()
         {new I()
           {void a()
             {try (DataOutputStream out = new Out().out)
               {final int s = refUsedChain.getStart();
                for(int i = 0; i < build.unitsNeededForFree; ++i) out.writeInt(m[s+i]);
               }
              catch(Exception E) {stop("Unable to write used chain to file:", File,  E, traceBack(E));}
             }
            boolean trace() {return false;}
           };
         }
       };
      new Put( countArea(), refCount .getCurrentStart(), "count");
      new Put(heightArea(), refHeight.getCurrentStart(), "height");
      freeAllLocks();
     }
    else                                                                                                                // Dump memory in non client server mode
     {dumpMemory(File+(FileNo != null ? FileNo.i() : ""));
     }
   }

  void saveTree(DataOutputStream Out) throws Exception                                                                  // Write a description of the current state of the tree to an output stream
   {Out.writeBoolean(immediate);
    Out.    writeInt(maxLeafSize);
    Out.    writeInt(maxBranchSize);
    Out.    writeInt(keyMaxSize);
    Out.    writeInt(numberOfNodes);
    Out.writeBoolean(clientServerMode);
//  mainMemory.dumpMemory(Out);
   }

  void saveTree(String File)                                                                                            // Write a description of the current state of the tree to a file
   {new I()
     {void a()
       {deleteFile(File);
        makePath(fpx(File));
        try (DataOutputStream out = new DataOutputStream(Files.newOutputStream(java.nio.file.Path.of(File))))
         {saveTree(out);
         }
        catch(Exception E) {stop("Unable to write tree into file:", File,  E, traceBack(E));}
       }
      boolean trace() {return false;}
     };

    final String t = tempFile(); dumpMainMemory(t);                                                                     // Dump main memory to a file even in client server mode
    new I()                                                                                                             // Instruction to concatenate the contents of memory to the description of the tree
     {void a()
       {addToFile(File, t);
        deleteFile(t);
       }
      boolean trace() {return false;}
     };
   }

  static Tree loadTree(DataInputStream In) throws Exception                                                              // Create a tree from the input stream, always in immediate, non-client-server mode regardless of the modes specified in the description.
   {final boolean immediate = In.readBoolean();
    final int   maxLeafSize = In.readInt();
    final int maxBranchSize = In.readInt();
    final int    keyMaxSize = In.readInt();
    final int numberOfNodes = In.readInt();
    final boolean        cs = In.readBoolean();
    final Tree t = new Tree(new Build().immediate(true).cs(false)
     .maxLeafSize(maxLeafSize).maxBranchSize(maxBranchSize).keyMaxSize(keyMaxSize).numberOfNodes(numberOfNodes));
    t.mainMemory.loadMemory(In);
    return t;
   }

  static Tree loadTree(String File)                                                                                     // Load memory from a file if supplied
   {if (File == null) return null;
    try (DataInputStream in = new DataInputStream(Files.newInputStream(java.nio.file.Path.of(File))))
     {return loadTree(in);
     }
    catch(Exception E) {stop("Unable to read treefrom file:", File,  E, traceBack(E));}
    return null;                                                                                                        // Should not be able to reach this
   }

//D1 Tests                                                                                                              // Tests

  void testsStartHere () {super.testsStartHere();}                                                                      // Divider between code to be tested and code to drive testing

  final static int[]random_32 = {12, 3, 27, 1, 23, 20, 8, 18, 2, 31, 25, 16, 13, 32, 11, 21, 5, 24, 4, 10, 26, 30, 9, 6, 29, 17, 28, 15, 14, 19, 7, 22};
  final static int[]random    = {5918,5624,2514,4291,1791,5109,7993,60,1345,2705,5849,1034,2085,4208,4590,7740,9367,6582,4178,5578,1120,378,7120,8646,5112,4903,1482,8005,3801,5439,4534,9524,6111,204,5459,248,4284,8037,5369,7334,3384,5193,2847,1660,5605,7371,3430,1786,1216,4282,2146,1969,7236,2187,136,2726,9480,5,4515,6082,969,5017,7809,9321,3826,9179,5781,3351,4819,4545,8607,4146,6682,1043,2890,2964,7472,9405,4348,8333,2915,9674,7225,4743,995,1321,3885,6061,9958,3901,4710,4185,4776,5070,8892,8506,6988,2317,9342,3764,9859,4724,5195,673,359,9740,2089,9942,3749,9208,1,7446,7023,5496,4206,3272,3527,8593,809,3149,4173,9605,9021,5120,5265,7121,8667,6911,4717,2535,2743,1289,1494,3788,6380,9366,2732,1501,8543,8013,5612,2393,7041,3350,3204,288,7213,1741,1238,9830,6722,4687,6758,8067,4443,5013,5374,6986,282,6762,192,340,5075,6970,7723,5913,1060,1641,1495,5738,1618,157,6891,173,7535,4952,9166,8950,8680,1974,5466,2383,3387,3392,2188,3140,6806,3131,6237,6249,7952,1114,9017,4285,7193,3191,3763,9087,7284,9170,6116,3717,6695,6538,6165,6449,8960,2897,6814,3283,6600,6151,4624,3992,5860,9557,1884,5585,2966,1061,6414,2431,9543,6654,7417,2617,878,8848,8241,3790,3370,8768,1694,9875,9882,8802,7072,3772,2689,5301,7921,7774,1614,494,2338,8638,4161,4523,5709,4305,17,9626,843,9284,3492,7755,5525,4423,9718,2237,7401,2686,8751,1585,5919,9444,3271,1490,7004,5980,3904,370,5930,6304,7737,93,5941,9079,4968,9266,262,2766,4999,2450,9518,5137,8405,483,8840,2231,700,8049,8823,9811,9378,3811,8074,153,1940,1998,4354,7830,7086,6132,9967,5680,448,1976,4101,7839,3122,4379,9296,4881,1246,4334,9457,5401,1945,9548,8290,1184,3464,132,2458,7704,1056,7554,6203,2270,6070,4889,7369,1676,485,3648,357,1912,9661,4246,1576,1836,4521,7667,6907,2098,8825,7404,4019,8284,3710,7202,7050,9870,3348,3624,9224,6601,7897,6288,3713,932,5596,353,2615,3273,833,1446,8624,2489,3872,486,1091,2493,4157,3611,6570,7107,9153,4543,9504,4746,1342,9737,3247,8984,3640,5698,7814,307,8775,1150,4330,3059,5784,2370,5248,4806,6107,9700,231,3566,5627,3957,5317,5415,8119,2588,9440,2961,9786,4769,466,5411,3080,7623,5031,2378,9286,4801,797,1527,2325,847,6341,5310,1926,9481,2115,2165,5255,5465,5561,3606,7673,7443,7243,8447,2348,7925,6447,8311,6729,4441,7763,8107,267,8135,9194,6775,3883,9639,612,5024,1351,7557,9241,5181,2239,8002,5446,747,166,325,9925,3820,9531,5163,3545,558,7103,7658,5670,8323,4821,6263,7982,59,3700,1082,4474,4353,8637,9558,5191,842,5925,6455,4092,9929,9961,290,3523,6290,7787,8266,7986,7269,6408,3620,406,5964,7289,1620,6726,1257,1993,7006,5545,2913,5093,5066,3019,7081,6760,6779,7061,9051,8852,8118,2340,6596,4594,9708,8430,8659,8920,9268,5431,9203,2823,1427,2203,6422,6193,5214,9566,8791,4964,7575,4350,56,2227,8545,5646,3089,2204,4081,487,8496,2258,4336,6955,3452,556,8602,8251,8569,8636,9430,1025,9459,7137,8392,3553,5945,9414,3078,1688,5480,327,8117,2289,2195,8564,9423,103,7724,3091,8548,7298,5279,6042,2855,3286,3542,9361,420,7020,4112,5320,5366,6379,114,9174,9744,592,5346,3985,3174,5157,9890,1605,3082,8099,4346,7256,8670,5687,6613,6620,1458,1045,7917,2980,2399,1433,3315,4084,178,7056,2132,2728,4421,9195,4181,6017,6229,2945,4627,2809,8816,6737,18,8981,3813,8890,5304,3789,6959,7476,1856,4197,6944,9578,5915,3060,9932,3463,67,7393,9857,5822,3187,501,653,8453,3691,9736,6845,1365,9645,4120,2157,8471,4436,6435,2758,7591,9805,7142,7612,4891,7342,5764,8683,8365,2967,6947,441,2116,6612,1399,7585,972,6548,5481,7733,7209,222,5903,6161,9172,9628,7348,1588,5992,6094,7176,4214,8702,2987,74,8486,9788,7164,5788,8535,8422,6826,1800,8965,4965,565,5609,4686,2556,9324,5000,9809,1994,4737,63,8992,4783,2536,4462,8868,6346,5553,3980,2670,1601,4272,8725,4698,7333,7826,9233,4198,1997,1687,4851,62,7893,8149,8015,341,2230,1280,5559,9756,3761,7834,6805,9287,4622,5748,2320,1958,9129,9649,1644,4323,5096,9490,7529,6444,7478,7044,9525,7713,234,7553,9099,9885,7135,6493,9793,6268,8363,2267,9157,9451,1438,9292,1637,3739,695,1090,4731,4549,5171,5975,7347,5192,5243,1084,2216,9860,3318,5594,5790,1107,220,9397,3378,1353,4498,6497,5442,7929,7377,9541,9871,9895,6742,9146,9409,292,6278,50,5288,2217,4923,6790,4730,9240,3006,3547,9347,7863,4275,3287,2673,7485,1915,9837,2931,3918,635,9131,1197,6250,3853,4303,790,5548,9993,3702,2446,3862,9652,4432,973,41,3507,8585,2444,1633,956,5789,1523,8657,4869,8580,8474,7093,7812,2549,7363,9315,6731,1130,7645,7018,7852,362,1636,2905,8006,4040,6643,8052,7021,3665,8383,715,1876,2783,3065,604,4566,8761,7911,1983,3836,5547,8495,8144,1950,2537,8575,640,8730,8303,1454,8165,6647,4762,909,9449,8640,9253,7293,8767,3004,4623,6862,8994,2520,1215,6299,8414,2576,6148,1510,313,3693,9843,8757,5774,8871,8061,8832,5573,5275,9452,1248,228,9749,2730};

  static void test_tree(boolean Ex)
   {sayCurrentTestName();
    final Tree t = new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(4).immediate(Ex));
                                           t.usedChainCount().ok(1);
    final Leaf   a = t.leaf(t.root());     t.usedChainCount().ok(1);
    final Leaf   b = t.leaf();             t.usedChainCount().ok(2);
    final Branch c = t.branch();           t.usedChainCount().ok(3);
    a.insert(t.new Int(2), t.new Int(22)); t.countInc();
    b.insert(t.new Int(4), t.new Int(44)); t.countInc();
    c.insert(t.new Int(5), t.new Int(55));

    final Leaf   A = t.leaf  (a.at);   t.isAllocated(a.at).ok(true);
    final Leaf   B = t.leaf  (b.at);   t.isAllocated(b.at).ok(true);
    final Branch C = t.branch(c.at);   t.isAllocated(c.at).ok(true);

    A.insert(t.One, t.new Int(11)); t.countInc();
    B.insert(t.new Int(3), t.new Int(33)); t.countInc();
    C.insert(t.new Int(6), t.new Int(66));
    t.dumpProgramState("AAAA");

    //stop(t.mainMemoryMd5Sum());
    t.ok(()->t.mainMemoryMd5Sum(), "dceacc9ed43947eec186188a80f56d21");

    //stop(t.dumpTree());
    if (Ex) ok  (t.dumpTree(), """
Tree memory dump
Leaf   size   :   25
Branch size   :   36
Node   size   :   64
MaxLeafSize   :    2
MaxBranchSize :    3
KeyMaxSize    :    1
NumberOfNodes :    4
Allocations   :    3
Number of Keys:    4
Height        :    1
Leaf           size:   2, count:   2
 Ref   Key  Data
   1     1    11
   0     2    22
Leaf   at:   1 size:   2, count:   2
 Ref   Key  Data
   1     3    33
   0     4    44
Branch at:   2 size:   3, count:   2, top:   0, level:   0
 Ref   Key  Data
   0     5    55
   1     6    66
""");

               t.isAllocated(a.at).ok(true);
    t.free(A); t.isAllocated(a.at).ok(false);  t.countDec(); t.countDec();
    t.dumpProgramState("BBBB");

    //stop(t.mainMemoryMd5Sum());
    t.ok(()->t.mainMemoryMd5Sum(), "d22f5e92a47355f3d95583b19ce3b61d");
    //stop(t.dumpTree());
    if (Ex) ok  (t.dumpTree(), """
Tree memory dump
Leaf   size   :   25
Branch size   :   36
Node   size   :   64
MaxLeafSize   :    2
MaxBranchSize :    3
KeyMaxSize    :    1
NumberOfNodes :    4
Allocations   :    2
Number of Keys:    2
Height        :    1
Leaf   at:   1 size:   2, count:   2
 Ref   Key  Data
   1     3    33
   0     4    44
Branch at:   2 size:   3, count:   2, top:   0, level:   0
 Ref   Key  Data
   0     5    55
   1     6    66
""");
               t.isAllocated(b.at).ok(true);
    t.free(b); t.isAllocated(b.at).ok(false);   t.countDec(); t.countDec();
    t.dumpProgramState("CCCC");

    //stop(t.mainMemoryMd5Sum());
    t.ok(()->t.mainMemoryMd5Sum(), "bfb7ecf1962fabd9e56ad2f0c109681b");
    //stop(t.dumpTree);
    if (Ex) ok(t.dumpTree(), """
Tree memory dump
Leaf   size   :   25
Branch size   :   36
Node   size   :   64
MaxLeafSize   :    2
MaxBranchSize :    3
KeyMaxSize    :    1
NumberOfNodes :    4
Allocations   :    1
Number of Keys:    0
Height        :    1
Branch at:   2 size:   3, count:   2, top:   0, level:   0
 Ref   Key  Data
   0     5    55
   1     6    66
""");

               t.isAllocated(c.at).ok(true);
    t.free(c); t.isAllocated(c.at).ok(false);
    t.dumpProgramState("DDDD");

    //stop(t.mainMemoryMd5Sum());
    t.ok(()->t.mainMemoryMd5Sum(), "8086166f88bb729cc446d7d9eb2924f8");
    //stop(t.dumpTree());
    if (Ex) ok(t.dumpTree(), """
Tree memory dump
Leaf   size   :   25
Branch size   :   36
Node   size   :   64
MaxLeafSize   :    2
MaxBranchSize :    3
KeyMaxSize    :    1
NumberOfNodes :    4
Allocations   :    0
Number of Keys:    0
Height        :    1
""");

    t.freeAllLocks();
    t.maxSteps(999_999);
    t.execute();
   }

  static void test_tree()
   {test_tree(true);
    test_tree(false);
   }

  static void test_insertAscending (boolean Ex)
   {sayCurrentTestName();

    final int  N = 32;
    final Tree t = new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).immediate(Ex))
     {protected void treeCode()
       {new ForCount(One, new Int(N+1))
         {void body(Int Index)
           {insert(Index, Index.Mul(11));
            count().ok(Index);
            dumpProgramState("AAAA");
           }
         };

        height().ok(3);

        //stop(mainMemoryMd5Sum());
        ok(()->mainMemoryMd5Sum(), "dd05fa1ff17e4ea180ceb40409f64af4");

        //stop(printTree());
        if (Ex) ok(printTree(), """
                                                 0008                                                              0016                                                                0024                                                         |
                                                 (0,0)                                                             (0,1)                                                               (0,5)   5                                                    |
                                                 [9,0]2                                                            [14,1]2                                                             [21,5]2                                                      |
       0002          0004          0006                         0010            0012             0014                              0018             0020             0022                               0026           0028           0030          |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
1,2           3,4           5,6             7,8        9,10             11,12           13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
""");

        //stop(showTree());
        if (Ex) ok(showTree(), """
                        0008                               0016                                0024                                |
   0002   0004   0006           0010     0012     0014              0018     0020     0022              0026     0028     0030     |
1,2    3,4    5,6    7,8    9,10    11,12    13,14    15,16    17,18    19,20    21,22    23,24    25,26    27,28    29,30    31,32|
""");

        final FirstEntry F   = new FirstEntry(); freeLock(F.leaf.i()); F.leaf.ok(3);
        final LastEntry  L   = new  LastEntry(); freeLock(L.leaf.i()); L.leaf.ok(2);

        final MaximumKey m_0 = new MaximumKey(new Int( 0));
        final MaximumKey m21 = new MaximumKey(new Int(21));
        final MaximumKey m14 = new MaximumKey(new Int(14));
        final MaximumKey m_9 = new MaximumKey(new Int( 9));

        ok(()->m_0, "Branch:  0,  maximum key: 32\n");
        ok(()->m21, "Branch: 21,  maximum key: 24\n");
        ok(()->m14, "Branch: 14,  maximum key: 16\n");
        ok(()->m_9, "Branch:  9,  maximum key:  8\n");

        final FindLeafForNextKey n_1 = new FindLeafForNextKey(new Int(1)); n_1.leaf.ok(3);
        final FindLeafForNextKey n_2 = new FindLeafForNextKey(new Int(2)); n_2.leaf.ok(4);

        usedChainCount().ok(21);
        delete(new Int(16));

        //stop(printTree());
        if (Ex) ok(printTree(), """
                                                 0008                                                              0015                                                                0024                                                         |
                                                 (0,0)                                                             (0,1)                                                               (0,5)   5                                                    |
                                                 [9,0]2                                                            [14,1]2                                                             [21,5]2                                                      |
       0002          0004          0006                         0010            0012             0014                              0018             0020             0022                               0026           0028           0030          |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
1,2           3,4           5,6             7,8        9,10             11,12           13,14               15            17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
""");

        ok(()->mainMemoryMd5Sum(), "014663e0e65b7c2b064442ec39ad6d7c");                                                 // Confirm that main memory in immediate and delayed modes arrives at the same state

        delete(new Int(15));

        //stop(printTree());
        if (Ex) ok(printTree(), """
                                                 0008                                             0014                                                                0024                                                         |
                                                 (0,0)                                            (0,1)                                                               (0,5)   5                                                    |
                                                 [9,0]2                                           [14,1]2                                                             [21,5]2                                                      |
       0002          0004          0006                         0010            0012                              0018             0020             0022                               0026           0028           0030          |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1) 12                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1                            [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
1,2           3,4           5,6             7,8        9,10             11,12              13,14         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)           (12,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
""");

        ok(()->mainMemoryMd5Sum(), "5f14f060847e85318501f0267100ee9c");                                                 // Confirm that main memory in immediate and delayed modes arrives at the same state

        usedChainCount().ok(20);
        freeAllLocks();
        maxSteps(9_999_999);
        execute();
       }
     };
   }

  static void test_insertAscending()
   {          test_insertAscending(true);
              test_insertAscending(false);
   }

  static void test_insertMerged(boolean Ex)
   {sayCurrentTestName();
    final int N = 32;
    final Tree t = new Tree(new Build().maxLeafSize(4).maxBranchSize(3).numberOfNodes(N).immediate(Ex))
     {protected void treeCode()
       {new ForCount(One, new Int(N+1))
         {void body(Int Index)
           {insert(Index, Index);
            count().ok(Index);
            dumpProgramState("AAAA");
           }
         };
        count().ok(N);

        //stop(mainMemoryMd5Sum(), printTree(), showTree());
        ok(()->mainMemoryMd5Sum(), "98919e38b5bf376b674f124a0bf9ad55");

        //stop(printTree());
        if (Ex) ok(printTree(), """
                                                          0016                                                                       |
                                                          (0,2)  5                                                                   |
                                                          [9,2]2                                                                     |
       0004          0008             0012                                   0020              0024              0028                |
       (9,0,0)       (9,0,1)          (9,0,5) 8                              (5,0,0)           (5,0,1)           (5,0,5) 2           |
       [3,0]1        [4,1]1           [7,5]1                                 [10,0]1           [6,1]1            [12,5]1             |
1,2,3,4       5,6,7,8       9,10,11,12         13,14,15,16        17,18,19,20       21,22,23,24       25,26,27,28         29,30,31,32|
(3,9,0)       (4,9,1)       (7,9,5)            (8,9)              (10,5,0)          (6,5,1)           (12,5,5)            (2,5)      |
""");


        //stop(showTree());
        if (Ex) ok(showTree(), """
                                               0016                                                        |
       0004       0008          0012                          0020           0024           0028           |
1,2,3,4    5,6,7,8    9,10,11,12    13,14,15,16    17,18,19,20    21,22,23,24    25,26,27,28    29,30,31,32|
""");

        usedChainCount().ok(11);
        maxSteps(9_999_999);
        execute();
       }
     };
   }

  static void test_insertMerged()
   {          test_insertMerged(true);
              test_insertMerged(false);
   }

  static void test_insertReverse(boolean Ex)
   {sayCurrentTestName();
    final int N = 32;
    final Tree t = new Tree(new Build().maxLeafSize(4).maxBranchSize(3).numberOfNodes(N).immediate(Ex))
     {protected void treeCode()
       {new ForCount(new Int(N))
         {void body(Int Index)
           {count().ok(Index);
            insert(new Int(N).Sub(Index), Index);
            dumpProgramState("AAAA");
           }
         };
        count().ok(N);

        //stop(mainMemoryMd5Sum(), printTree(), showTree());
        ok(()->mainMemoryMd5Sum(), "d1a49a3b11edfb74bcc7d31172f806c3");

        //stop(printTree());
        if (Ex) ok(printTree(), """
                                                           0016                                                                       |
                                                           (0,2)  5                                                                   |
                                                           [9,2]2                                                                     |
        0004          0008             0012                                   0020              0024              0028                |
        (9,0,0)       (9,0,1)          (9,0,5) 8                              (5,0,0)           (5,0,1)           (5,0,5) 2           |
        [12,0]1       [6,1]1           [10,5]1                                [7,0]1            [4,1]1            [3,5]1              |
1,2,3,4        5,6,7,8       9,10,11,12         13,14,15,16        17,18,19,20       21,22,23,24       25,26,27,28         29,30,31,32|
(12,9,0)       (6,9,1)       (10,9,5)           (8,9)              (7,5,0)           (4,5,1)           (3,5,5)             (2,5)      |
""");

        //stop(showTree());
        if (Ex) ok(showTree(), """
                                               0016                                                        |
       0004       0008          0012                          0020           0024           0028           |
1,2,3,4    5,6,7,8    9,10,11,12    13,14,15,16    17,18,19,20    21,22,23,24    25,26,27,28    29,30,31,32|
""");

        usedChainCount().ok(11);
        maxSteps(9_999_999);
        execute();
       }
     };
   }

  static void test_insertReverse()
   {          test_insertReverse(true);
              test_insertReverse(false);
   }

  static void test_insertRandom32(boolean Ex)
   {sayCurrentTestName();

    final int  N = random_32.length;
    final Tree t = new Tree(new Build().maxLeafSize(4).maxBranchSize(3).numberOfNodes(N).immediate(Ex))
     {protected void treeCode()
       {final VerilogArrays.Array a = verilogArrays().new Array("loadRandomKeys", random_32);                           // Create an array of the random keys to be inserted from Verilog

        new ForCount(N)
         {void body(Int Index)
           {final Int k = new Int("Key", Index);

            k.S();                                                                                                      // Load index of item we want
            new I()
             {void        a() {k.targetInt(random_32[Index.i()]); k.setValid();}
              String      v() {return intMemory().writeInt() + " <= "+a.dataRegisterName()+";";}                        // Translate index into key
              boolean trace() {return false;}
             };
            k.TW();                                                                                                     // Write key into variable
            count().ok(Index);
            insert(k, Index);
            dumpProgramState("AAAA");
           }
         };
        count().ok(N);

        //stop(mainMemoryMd5Sum(), printTree(), showTree());
        ok(()->mainMemoryMd5Sum(), "f5ffb9e10a86f19202620b7726547c23");

        //stop(printTree());
        if (Ex) ok(printTree(), """
                                                       0012                                                                 0025                                         |
                                                       (0,2)                                                                (0,4)   6                                    |
                                                       [5,2]2                                                               [10,4]2                                      |
       0003           0005          0008                                0016               0020             0023                            0027           0030          |
       (5,0,1)        (5,0,2)       (5,0,4) 4                           (10,0,1)           (10,0,4)         (10,0,5) 7                      (6,0,2)        (6,0,4) 2     |
       [1,1]1         [13,2]1       [8,4]1                              [11,1]1            [3,4]1           [14,5]1                         [9,2]1         [12,4]1       |
1,2,3         4,5            6,7,8           9,10,11,12      13,14,15,16        17,18,19,20        21,22,23           24,25          26,27         28,29,30         31,32|
(1,5,1)       (13,5,2)       (8,5,4)         (4,5)           (11,10,1)          (3,10,4)           (14,10,5)          (7,10)         (9,6,2)       (12,6,4)         (2,6)|
""");

        //stop(showTree());
        if (Ex) ok(showTree(), """
                                   0012                                               0025                          |
     0003   0005     0008                         0016           0020        0023              0027        0030     |
1,2,3    4,5    6,7,8    9,10,11,12    13,14,15,16    17,18,19,20    21,22,23    24,25    26,27    28,29,30    31,32|
""");

        freeAllLocks();
        usedChainCount().ok(15);
        maxSteps(9_999_999);
        execute();
       }
     };
   }

  static void test_insertRandom32()
   {          test_insertRandom32(true);
              test_insertRandom32(false);
   }

  static void test_deleteAscending(boolean Ex)
   {sayCurrentTestName();
    final int N = 32;
    final String saveFile = "/tmp/memory/deleteAscending"+N;

    final Tree t = new Tree(new Build().maxLeafSize(4).maxBranchSize(3).numberOfNodes(N).immediate(Ex))
     {protected void treeCode()
       {if (fileExists(saveFile))
         {loadMemory(saveFile);
         }
        else
         {new ForCount(One, new Int(N+1))
           {void body(Int Index)
             {insert(Index, Index.Mul(11));
              dumpProgramState("AAAA");
              if (immediate())
               {final int i = Index.i();
                if (i >= 1 && i <=  4) height().ok(1);
                if (i >= 5 && i <= 16) height().ok(2);
                if (i >= 17)           height().ok(3);
               }
             }
           };
          count().ok(N);
          dumpMemory(saveFile);
         }
        dumpProgramState("BBBB");

        final StringBuilder s = Ex ? printTree() : null;
        final StringBuilder m = new StringBuilder();

        new ForCount(new Int(N))
         {void body(Int Index)
           {final Int k = Index.Inc();
            final FirstEntry f = new FirstEntry();
            f.key.ok(k);
            count().ok(new Int("count").set(N).sub(Index));
            delete(k).ok(k.Mul(11));
            if (Ex) s.append(printTree());

            final Int c = usedChainCount();                                                                             // Check the used chain counts
            new I()
             {void a()
               {final int i = Index.i(), C = c.i();
                if (i >=  0 && i <=  2) ok(C, 11);
                if (i >=  3 && i <=  6) ok(C, 10);
                if (i >=  7 && i <= 10) ok(C,  9);
                if (i >= 11 && i <= 14) ok(C,  8);
                if (i >= 15 && i <= 18) ok(C,  5);
                if (i >= 19 && i <= 22) ok(C,  4);
                if (i >= 23 && i <= 26) ok(C,  3);
                if (i >= 27)            ok(C,  1);
               }
              boolean trace() {return false;}
             };

            new I() {void a() {m.append(mainMemoryMd5Sum()+"\n");} boolean trace() {return false;}};
            dumpProgramState("BBBB");
            if (immediate())
             {final int i = Index.i();
              if (i >=  0 && i <= 14) height().ok(3);
              if (i >= 16 && i <= 26) height().ok(2);
              if (i >= 27)            height().ok(1);
             }
           }
         };
        count().ok(0);
        final FirstEntry F = new FirstEntry(); F.key.valid().ok(false);

        //stop(m);
        ok(()->m, """
dd04065aff3fcd3460f9168711bb0f25
da2ef76668de4c51f7955528ca430604
1a6367827c0954ab873e2cc82a83024e
dfbf18641cd7e1e246b82c069fd3e317
c0c330c9de5d0014e9a6208894636d1c
c8d9e0f63bb1847677c73a4eba3a9f12
d3b384ef22c386426f777a708c807d0d
a6e8237215395937793005870a5e0ef6
acb9348f520fbe2315fc102e7463ea76
9273e42d91be8e9223b7dff651c913e5
2ba4412ef5f6640becc28a34648b29df
54308066154407b182b0323c61b95c55
a6d69bb6ed9297759486cd39d6e3f34f
aeb5971a367661b45893b570013a7f39
644e333c2fcdbe8a07d320268fb45f60
4d46f58b2918751cb318e8a032ba88f3
de6907a2ace72796428ef24724285c61
f435db4b2cccb979f8de8c60299c5d67
85753f4a5b69466005f9245b857aa418
50bad1f1dce030dfed7994040dc5280b
4932435a46f0844e5a0bd5ceb0aa7121
12d4c16549f92a975adacc51a93ed24a
525bfd85f88f77a1c16590dd0e7226b7
6cef853a6fa1b89b943964c7bd3f9a65
bd7f48770401692b98c7c36872021d10
15d35043f7727dd551d13469839596cc
39986fe79ad21d357df4bfda426c1a08
1be9a1854078ec4b54cb2c7014efd3ff
534efbabb61611f7f07ccf9f663bc2c9
f77a8a1ad33c39d9a0ef839f4cc8494e
e361481946a9c3820304dc22786c247b
9388f54fb94f356507a59b3ef41e7546
""");

        //stop(s);
        if (Ex) ok(""+s, """
                                                          0016                                                                       |
                                                          (0,2)  5                                                                   |
                                                          [9,2]2                                                                     |
       0004          0008             0012                                   0020              0024              0028                |
       (9,0,0)       (9,0,1)          (9,0,5) 8                              (5,0,0)           (5,0,1)           (5,0,5) 2           |
       [3,0]1        [4,1]1           [7,5]1                                 [10,0]1           [6,1]1            [12,5]1             |
1,2,3,4       5,6,7,8       9,10,11,12         13,14,15,16        17,18,19,20       21,22,23,24       25,26,27,28         29,30,31,32|
(3,9,0)       (4,9,1)       (7,9,5)            (8,9)              (10,5,0)          (6,5,1)           (12,5,5)            (2,5)      |
                                                          0016                                                                       |
                                                          (0,2)  5                                                                   |
                                                          [9,2]2                                                                     |
       0004          0008             0012                                   0020              0024              0028                |
       (9,0,0)       (9,0,1)          (9,0,5) 8                              (5,0,0)           (5,0,1)           (5,0,5) 2           |
       [3,0]1        [4,1]1           [7,5]1                                 [10,0]1           [6,1]1            [12,5]1             |
2,3,4         5,6,7,8       9,10,11,12         13,14,15,16        17,18,19,20       21,22,23,24       25,26,27,28         29,30,31,32|
(3,9,0)       (4,9,1)       (7,9,5)            (8,9)              (10,5,0)          (6,5,1)           (12,5,5)            (2,5)      |
                                                          0016                                                                       |
                                                          (0,2)  5                                                                   |
                                                          [9,2]2                                                                     |
       0004          0008             0012                                   0020              0024              0028                |
       (9,0,0)       (9,0,1)          (9,0,5) 8                              (5,0,0)           (5,0,1)           (5,0,5) 2           |
       [3,0]1        [4,1]1           [7,5]1                                 [10,0]1           [6,1]1            [12,5]1             |
3,4           5,6,7,8       9,10,11,12         13,14,15,16        17,18,19,20       21,22,23,24       25,26,27,28         29,30,31,32|
(3,9,0)       (4,9,1)       (7,9,5)            (8,9)              (10,5,0)          (6,5,1)           (12,5,5)            (2,5)      |
                                                          0016                                                                       |
                                                          (0,2)  5                                                                   |
                                                          [9,2]2                                                                     |
       0004          0008             0012                                   0020              0024              0028                |
       (9,0,0)       (9,0,1)          (9,0,5) 8                              (5,0,0)           (5,0,1)           (5,0,5) 2           |
       [3,0]1        [4,1]1           [7,5]1                                 [10,0]1           [6,1]1            [12,5]1             |
4             5,6,7,8       9,10,11,12         13,14,15,16        17,18,19,20       21,22,23,24       25,26,27,28         29,30,31,32|
(3,9,0)       (4,9,1)       (7,9,5)            (8,9)              (10,5,0)          (6,5,1)           (12,5,5)            (2,5)      |
                                            0016                                                                       |
                                            (0,2)  5                                                                   |
                                            [9,2]2                                                                     |
       0008             0012                                   0020              0024              0028                |
       (9,0,1)          (9,0,5) 8                              (5,0,0)           (5,0,1)           (5,0,5) 2           |
       [4,1]1           [7,5]1                                 [10,0]1           [6,1]1            [12,5]1             |
5,6,7,8       9,10,11,12         13,14,15,16        17,18,19,20       21,22,23,24       25,26,27,28         29,30,31,32|
(4,9,1)       (7,9,5)            (8,9)              (10,5,0)          (6,5,1)           (12,5,5)            (2,5)      |
                                            0016                                                                       |
                                            (0,2)  5                                                                   |
                                            [9,2]2                                                                     |
       0008             0012                                   0020              0024              0028                |
       (9,0,1)          (9,0,5) 8                              (5,0,0)           (5,0,1)           (5,0,5) 2           |
       [4,1]1           [7,5]1                                 [10,0]1           [6,1]1            [12,5]1             |
6,7,8         9,10,11,12         13,14,15,16        17,18,19,20       21,22,23,24       25,26,27,28         29,30,31,32|
(4,9,1)       (7,9,5)            (8,9)              (10,5,0)          (6,5,1)           (12,5,5)            (2,5)      |
                                            0016                                                                       |
                                            (0,2)  5                                                                   |
                                            [9,2]2                                                                     |
       0008             0012                                   0020              0024              0028                |
       (9,0,1)          (9,0,5) 8                              (5,0,0)           (5,0,1)           (5,0,5) 2           |
       [4,1]1           [7,5]1                                 [10,0]1           [6,1]1            [12,5]1             |
7,8           9,10,11,12         13,14,15,16        17,18,19,20       21,22,23,24       25,26,27,28         29,30,31,32|
(4,9,1)       (7,9,5)            (8,9)              (10,5,0)          (6,5,1)           (12,5,5)            (2,5)      |
                                            0016                                                                       |
                                            (0,2)  5                                                                   |
                                            [9,2]2                                                                     |
       0008             0012                                   0020              0024              0028                |
       (9,0,1)          (9,0,5) 8                              (5,0,0)           (5,0,1)           (5,0,5) 2           |
       [4,1]1           [7,5]1                                 [10,0]1           [6,1]1            [12,5]1             |
8             9,10,11,12         13,14,15,16        17,18,19,20       21,22,23,24       25,26,27,28         29,30,31,32|
(4,9,1)       (7,9,5)            (8,9)              (10,5,0)          (6,5,1)           (12,5,5)            (2,5)      |
                              0016                                                                       |
                              (0,2)  5                                                                   |
                              [9,2]2                                                                     |
          0012                                   0020              0024              0028                |
          (9,0,5) 8                              (5,0,0)           (5,0,1)           (5,0,5) 2           |
          [7,5]1                                 [10,0]1           [6,1]1            [12,5]1             |
9,10,11,12         13,14,15,16        17,18,19,20       21,22,23,24       25,26,27,28         29,30,31,32|
(7,9,5)            (8,9)              (10,5,0)          (6,5,1)           (12,5,5)            (2,5)      |
                            0016                                                                       |
                            (0,2)  5                                                                   |
                            [9,2]2                                                                     |
        0012                                   0020              0024              0028                |
        (9,0,5) 8                              (5,0,0)           (5,0,1)           (5,0,5) 2           |
        [7,5]1                                 [10,0]1           [6,1]1            [12,5]1             |
10,11,12         13,14,15,16        17,18,19,20       21,22,23,24       25,26,27,28         29,30,31,32|
(7,9,5)          (8,9)              (10,5,0)          (6,5,1)           (12,5,5)            (2,5)      |
                           0016                                                                       |
                           (0,2)  5                                                                   |
                           [9,2]2                                                                     |
       0012                                   0020              0024              0028                |
       (9,0,5) 8                              (5,0,0)           (5,0,1)           (5,0,5) 2           |
       [7,5]1                                 [10,0]1           [6,1]1            [12,5]1             |
11,12           13,14,15,16        17,18,19,20       21,22,23,24       25,26,27,28         29,30,31,32|
(7,9,5)         (8,9)              (10,5,0)          (6,5,1)           (12,5,5)            (2,5)      |
                           0016                                                                       |
                           (0,2)  5                                                                   |
                           [9,2]2                                                                     |
       0012                                   0020              0024              0028                |
       (9,0,5) 8                              (5,0,0)           (5,0,1)           (5,0,5) 2           |
       [7,5]1                                 [10,0]1           [6,1]1            [12,5]1             |
12              13,14,15,16        17,18,19,20       21,22,23,24       25,26,27,28         29,30,31,32|
(7,9,5)         (8,9)              (10,5,0)          (6,5,1)           (12,5,5)            (2,5)      |
             0016                                                                       |
             (0,2)  5                                                                   |
             [9,2]2                                                                     |
                                0020              0024              0028                |
 8                              (5,0,0)           (5,0,1)           (5,0,5) 2           |
                                [10,0]1           [6,1]1            [12,5]1             |
  13,14,15,16        17,18,19,20       21,22,23,24       25,26,27,28         29,30,31,32|
  (8,9)              (10,5,0)          (6,5,1)           (12,5,5)            (2,5)      |
          0016                                                                       |
          (0,2)  5                                                                   |
          [9,2]2                                                                     |
                             0020              0024              0028                |
 8                           (5,0,0)           (5,0,1)           (5,0,5) 2           |
                             [10,0]1           [6,1]1            [12,5]1             |
  14,15,16        17,18,19,20       21,22,23,24       25,26,27,28         29,30,31,32|
  (8,9)           (10,5,0)          (6,5,1)           (12,5,5)            (2,5)      |
       0016                                                                       |
       (0,2)  5                                                                   |
       [9,2]2                                                                     |
                          0020              0024              0028                |
 8                        (5,0,0)           (5,0,1)           (5,0,5) 2           |
                          [10,0]1           [6,1]1            [12,5]1             |
  15,16        17,18,19,20       21,22,23,24       25,26,27,28         29,30,31,32|
  (8,9)        (10,5,0)          (6,5,1)           (12,5,5)            (2,5)      |
       0016                                                                       |
       (0,2)  5                                                                   |
       [9,2]2                                                                     |
                          0020              0024              0028                |
 8                        (5,0,0)           (5,0,1)           (5,0,5) 2           |
                          [10,0]1           [6,1]1            [12,5]1             |
  16           17,18,19,20       21,22,23,24       25,26,27,28         29,30,31,32|
  (8,9)        (10,5,0)          (6,5,1)           (12,5,5)            (2,5)      |
           0020              0024             0028                |
           (0,0)             (0,1)            (0,5)   2           |
           [10,0]1           [6,1]1           [12,5]1             |
17,18,19,20       21,22,23,24      25,26,27,28         29,30,31,32|
(10,0,0)          (6,0,1)          (12,0,5)            (2,0)      |
        0020              0024             0028                |
        (0,0)             (0,1)            (0,5)   2           |
        [10,0]1           [6,1]1           [12,5]1             |
18,19,20       21,22,23,24      25,26,27,28         29,30,31,32|
(10,0,0)       (6,0,1)          (12,0,5)            (2,0)      |
        0020              0024             0028                |
        (0,0)             (0,1)            (0,5)   2           |
        [10,0]1           [6,1]1           [12,5]1             |
19,20          21,22,23,24      25,26,27,28         29,30,31,32|
(10,0,0)       (6,0,1)          (12,0,5)            (2,0)      |
        0020              0024             0028                |
        (0,0)             (0,1)            (0,5)   2           |
        [10,0]1           [6,1]1           [12,5]1             |
20             21,22,23,24      25,26,27,28         29,30,31,32|
(10,0,0)       (6,0,1)          (12,0,5)            (2,0)      |
           0024             0028                |
           (0,1)            (0,5)   2           |
           [6,1]1           [12,5]1             |
21,22,23,24      25,26,27,28         29,30,31,32|
(6,0,1)          (12,0,5)            (2,0)      |
        0024             0028                |
        (0,1)            (0,5)   2           |
        [6,1]1           [12,5]1             |
22,23,24      25,26,27,28         29,30,31,32|
(6,0,1)       (12,0,5)            (2,0)      |
       0024             0028                |
       (0,1)            (0,5)   2           |
       [6,1]1           [12,5]1             |
23,24        25,26,27,28         29,30,31,32|
(6,0,1)      (12,0,5)            (2,0)      |
       0024             0028                |
       (0,1)            (0,5)   2           |
       [6,1]1           [12,5]1             |
24           25,26,27,28         29,30,31,32|
(6,0,1)      (12,0,5)            (2,0)      |
           0028                |
           (0,5)   2           |
           [12,5]1             |
25,26,27,28         29,30,31,32|
(12,0,5)            (2,0)      |
        0028                |
        (0,5)   2           |
        [12,5]1             |
26,27,28         29,30,31,32|
(12,0,5)         (2,0)      |
        0028                |
        (0,5)   2           |
        [12,5]1             |
27,28            29,30,31,32|
(12,0,5)         (2,0)      |
        0028                |
        (0,5)   2           |
        [12,5]1             |
28               29,30,31,32|
(12,0,5)         (2,0)      |
29,30,31,32|
30,31,32|
31,32|
32|
""");
        scDieAreaX = 500; scDieAreaY = 550;
        freeAllLocks();
        maxSteps(9_999_999);
        execute();
       }
     };
   }

  static void test_deleteAscending()
   {          test_deleteAscending(true);
              test_deleteAscending(false);
   }

  static void test_deleteDescending(boolean Ex)
   {sayCurrentTestName();
    final int  N = 32;
    final String saveFile = "/tmp/memory/deleteAscending"+N;

    final Tree t = new Tree(new Build().maxLeafSize(4).maxBranchSize(3).numberOfNodes(N).immediate(Ex))
     {protected void treeCode()
       {if (fileExists(saveFile))
         {loadMemory(saveFile);
         }
        else
         {new ForCount(One, new Int(N+1))
           {void body(Int Index)
             {insert(Index, Index.Mul(11));
              dumpProgramState("AAAA");
             }
           };
         }
        dumpProgramState("BBBB");

        final StringBuilder s = Ex ? printTree() : null;
        final StringBuilder m = new StringBuilder();

        new ForCount(new Int(N))
         {void body(Int Index)
           {final Int k = new Int(N).Sub(Index);
            count().ok(k);
            delete(k).ok(k.Mul(11));
            if (Ex) s.append(printTree());
            new I() {void a() {m.append(mainMemoryMd5Sum()+"\n");} boolean trace() {return false;}};
            final Int c = usedChainCount();                                                                             // Check the used chain counts
            new I()
             {void a()
               {final int i = Index.i(), C = c.i();
                if (i >=  0 && i <=  2) ok(C, 11);
                if (i >=  3 && i <=  6) ok(C, 10);
                if (i >=  7 && i <= 10) ok(C,  9);
                if (i >= 11 && i <= 14) ok(C,  8);
                if (i >= 15 && i <= 18) ok(C,  5);
                if (i >= 19 && i <= 22) ok(C,  4);
                if (i >= 23 && i <= 26) ok(C,  3);
                if (i >= 27)            ok(C,  1);
               }
              boolean trace() {return false;}
             };

            dumpProgramState("BBBB");
           }
         };
        count().ok(0);

        //stop(m);
        ok(()->m, """
7ad7324119891b05dc580dc5d02119fc
89d5221fa1eeb6a0f9691e89961b1b46
6205545a14c7d7bba9417e875fd35cf9
f2b9f04e1a381c34a55c30162b3e1802
6ade9bd040f2c26245a829bc0a8583a7
169b0e7aa000a31c5c357dce2f5e8b92
39c425624da371f13767548716518dd7
d9005d74b381833fc848c461bd4740ad
3dff794b1276077ff13c0a8fc7e7aa8c
88b2106dbd5d70a1a665d98847c4318b
f71bb1bf763c29c42e130ddc4ec730a7
5637f3c82e26e17a87cd017bffa341fe
0653ed6eec48d40c541cc435bb8c0275
74774956d7f2d0e069b54262c5e23c1e
f72404a70e1247906adbbde6cfe50356
1a89df5b575b15e139b279d626e71225
8557e6fd842a04b56e2183cba6ff6c7c
c08c77a27f104fdcd73c9aa3193365a7
6f220274672321fbc7299c493091d4ea
0dae0348772a676586aef1aa036817f8
26efd9c84146f55f1b217fb7cf672188
d6cd007783e5d292b944d48f7af2771f
34b27243c005281b99aa233e598a7389
8d760ece6ce2358beb053c7ff6880e53
98a0d3ef9c4292343bb8df90c6db7a07
a90e57bbd159479389b2f80121c89562
889cb7d1951b6174fc3896e8b52910cc
5b6ccf47632d9b1b7de5c739820978b6
006d07ccc8be80d8254a4eafacef4516
be7c4f3361bc67aa48390569fa2dbe86
64a3d8e36b5310d9149a9a1215e81ba6
8b2a735f2510878b481cbb9834b73c43
""");

        //stop(s);
        if (Ex) ok(""+s, """
                                                          0016                                                                       |
                                                          (0,2)  5                                                                   |
                                                          [9,2]2                                                                     |
       0004          0008             0012                                   0020              0024              0028                |
       (9,0,0)       (9,0,1)          (9,0,5) 8                              (5,0,0)           (5,0,1)           (5,0,5) 2           |
       [3,0]1        [4,1]1           [7,5]1                                 [10,0]1           [6,1]1            [12,5]1             |
1,2,3,4       5,6,7,8       9,10,11,12         13,14,15,16        17,18,19,20       21,22,23,24       25,26,27,28         29,30,31,32|
(3,9,0)       (4,9,1)       (7,9,5)            (8,9)              (10,5,0)          (6,5,1)           (12,5,5)            (2,5)      |
                                                          0016                                                                    |
                                                          (0,2)  5                                                                |
                                                          [9,2]2                                                                  |
       0004          0008             0012                                   0020              0024              0028             |
       (9,0,0)       (9,0,1)          (9,0,5) 8                              (5,0,0)           (5,0,1)           (5,0,5) 2        |
       [3,0]1        [4,1]1           [7,5]1                                 [10,0]1           [6,1]1            [12,5]1          |
1,2,3,4       5,6,7,8       9,10,11,12         13,14,15,16        17,18,19,20       21,22,23,24       25,26,27,28         29,30,31|
(3,9,0)       (4,9,1)       (7,9,5)            (8,9)              (10,5,0)          (6,5,1)           (12,5,5)            (2,5)   |
                                                          0016                                                                 |
                                                          (0,2)  5                                                             |
                                                          [9,2]2                                                               |
       0004          0008             0012                                   0020              0024              0028          |
       (9,0,0)       (9,0,1)          (9,0,5) 8                              (5,0,0)           (5,0,1)           (5,0,5) 2     |
       [3,0]1        [4,1]1           [7,5]1                                 [10,0]1           [6,1]1            [12,5]1       |
1,2,3,4       5,6,7,8       9,10,11,12         13,14,15,16        17,18,19,20       21,22,23,24       25,26,27,28         29,30|
(3,9,0)       (4,9,1)       (7,9,5)            (8,9)              (10,5,0)          (6,5,1)           (12,5,5)            (2,5)|
                                                          0016                                                                 |
                                                          (0,2)  5                                                             |
                                                          [9,2]2                                                               |
       0004          0008             0012                                   0020              0024              0028          |
       (9,0,0)       (9,0,1)          (9,0,5) 8                              (5,0,0)           (5,0,1)           (5,0,5) 2     |
       [3,0]1        [4,1]1           [7,5]1                                 [10,0]1           [6,1]1            [12,5]1       |
1,2,3,4       5,6,7,8       9,10,11,12         13,14,15,16        17,18,19,20       21,22,23,24       25,26,27,28         29   |
(3,9,0)       (4,9,1)       (7,9,5)            (8,9)              (10,5,0)          (6,5,1)           (12,5,5)            (2,5)|
                                                          0016                                                      |
                                                          (0,2)  5                                                  |
                                                          [9,2]2                                                    |
       0004          0008             0012                                   0020              0024                 |
       (9,0,0)       (9,0,1)          (9,0,5) 8                              (5,0,0)           (5,0,1) 12           |
       [3,0]1        [4,1]1           [7,5]1                                 [10,0]1           [6,1]1               |
1,2,3,4       5,6,7,8       9,10,11,12         13,14,15,16        17,18,19,20       21,22,23,24          25,26,27,28|
(3,9,0)       (4,9,1)       (7,9,5)            (8,9)              (10,5,0)          (6,5,1)              (12,5)     |
                                                          0016                                                   |
                                                          (0,2)  5                                               |
                                                          [9,2]2                                                 |
       0004          0008             0012                                   0020              0024              |
       (9,0,0)       (9,0,1)          (9,0,5) 8                              (5,0,0)           (5,0,1) 12        |
       [3,0]1        [4,1]1           [7,5]1                                 [10,0]1           [6,1]1            |
1,2,3,4       5,6,7,8       9,10,11,12         13,14,15,16        17,18,19,20       21,22,23,24          25,26,27|
(3,9,0)       (4,9,1)       (7,9,5)            (8,9)              (10,5,0)          (6,5,1)              (12,5)  |
                                                          0016                                                 |
                                                          (0,2)  5                                             |
                                                          [9,2]2                                               |
       0004          0008             0012                                   0020              0024            |
       (9,0,0)       (9,0,1)          (9,0,5) 8                              (5,0,0)           (5,0,1) 12      |
       [3,0]1        [4,1]1           [7,5]1                                 [10,0]1           [6,1]1          |
1,2,3,4       5,6,7,8       9,10,11,12         13,14,15,16        17,18,19,20       21,22,23,24          25,26 |
(3,9,0)       (4,9,1)       (7,9,5)            (8,9)              (10,5,0)          (6,5,1)              (12,5)|
                                                          0016                                                 |
                                                          (0,2)  5                                             |
                                                          [9,2]2                                               |
       0004          0008             0012                                   0020              0024            |
       (9,0,0)       (9,0,1)          (9,0,5) 8                              (5,0,0)           (5,0,1) 12      |
       [3,0]1        [4,1]1           [7,5]1                                 [10,0]1           [6,1]1          |
1,2,3,4       5,6,7,8       9,10,11,12         13,14,15,16        17,18,19,20       21,22,23,24          25    |
(3,9,0)       (4,9,1)       (7,9,5)            (8,9)              (10,5,0)          (6,5,1)              (12,5)|
                                                          0016                                   |
                                                          (0,2)  5                               |
                                                          [9,2]2                                 |
       0004          0008             0012                                   0020                |
       (9,0,0)       (9,0,1)          (9,0,5) 8                              (5,0,0) 6           |
       [3,0]1        [4,1]1           [7,5]1                                 [10,0]1             |
1,2,3,4       5,6,7,8       9,10,11,12         13,14,15,16        17,18,19,20         21,22,23,24|
(3,9,0)       (4,9,1)       (7,9,5)            (8,9)              (10,5,0)            (6,5)      |
                                                          0016                                |
                                                          (0,2)  5                            |
                                                          [9,2]2                              |
       0004          0008             0012                                   0020             |
       (9,0,0)       (9,0,1)          (9,0,5) 8                              (5,0,0) 6        |
       [3,0]1        [4,1]1           [7,5]1                                 [10,0]1          |
1,2,3,4       5,6,7,8       9,10,11,12         13,14,15,16        17,18,19,20         21,22,23|
(3,9,0)       (4,9,1)       (7,9,5)            (8,9)              (10,5,0)            (6,5)   |
                                                          0016                             |
                                                          (0,2)  5                         |
                                                          [9,2]2                           |
       0004          0008             0012                                   0020          |
       (9,0,0)       (9,0,1)          (9,0,5) 8                              (5,0,0) 6     |
       [3,0]1        [4,1]1           [7,5]1                                 [10,0]1       |
1,2,3,4       5,6,7,8       9,10,11,12         13,14,15,16        17,18,19,20         21,22|
(3,9,0)       (4,9,1)       (7,9,5)            (8,9)              (10,5,0)            (6,5)|
                                                          0016                             |
                                                          (0,2)  5                         |
                                                          [9,2]2                           |
       0004          0008             0012                                   0020          |
       (9,0,0)       (9,0,1)          (9,0,5) 8                              (5,0,0) 6     |
       [3,0]1        [4,1]1           [7,5]1                                 [10,0]1       |
1,2,3,4       5,6,7,8       9,10,11,12         13,14,15,16        17,18,19,20         21   |
(3,9,0)       (4,9,1)       (7,9,5)            (8,9)              (10,5,0)            (6,5)|
                                                          0016                  |
                                                          (0,2)  5              |
                                                          [9,2]2                |
       0004          0008             0012                                      |
       (9,0,0)       (9,0,1)          (9,0,5) 8                    10           |
       [3,0]1        [4,1]1           [7,5]1                                    |
1,2,3,4       5,6,7,8       9,10,11,12         13,14,15,16           17,18,19,20|
(3,9,0)       (4,9,1)       (7,9,5)            (8,9)                 (10,5)     |
                                                          0016               |
                                                          (0,2)  5           |
                                                          [9,2]2             |
       0004          0008             0012                                   |
       (9,0,0)       (9,0,1)          (9,0,5) 8                    10        |
       [3,0]1        [4,1]1           [7,5]1                                 |
1,2,3,4       5,6,7,8       9,10,11,12         13,14,15,16           17,18,19|
(3,9,0)       (4,9,1)       (7,9,5)            (8,9)                 (10,5)  |
                                                          0016             |
                                                          (0,2)  5         |
                                                          [9,2]2           |
       0004          0008             0012                                 |
       (9,0,0)       (9,0,1)          (9,0,5) 8                    10      |
       [3,0]1        [4,1]1           [7,5]1                               |
1,2,3,4       5,6,7,8       9,10,11,12         13,14,15,16           17,18 |
(3,9,0)       (4,9,1)       (7,9,5)            (8,9)                 (10,5)|
                                                          0016             |
                                                          (0,2)  5         |
                                                          [9,2]2           |
       0004          0008             0012                                 |
       (9,0,0)       (9,0,1)          (9,0,5) 8                    10      |
       [3,0]1        [4,1]1           [7,5]1                               |
1,2,3,4       5,6,7,8       9,10,11,12         13,14,15,16           17    |
(3,9,0)       (4,9,1)       (7,9,5)            (8,9)                 (10,5)|
       0004         0008            0012               |
       (0,0)        (0,1)           (0,5)  8           |
       [3,0]1       [4,1]1          [7,5]1             |
1,2,3,4      5,6,7,8      9,10,11,12        13,14,15,16|
(3,0,0)      (4,0,1)      (7,0,5)           (8,0)      |
       0004         0008            0012            |
       (0,0)        (0,1)           (0,5)  8        |
       [3,0]1       [4,1]1          [7,5]1          |
1,2,3,4      5,6,7,8      9,10,11,12        13,14,15|
(3,0,0)      (4,0,1)      (7,0,5)           (8,0)   |
       0004         0008            0012         |
       (0,0)        (0,1)           (0,5)  8     |
       [3,0]1       [4,1]1          [7,5]1       |
1,2,3,4      5,6,7,8      9,10,11,12        13,14|
(3,0,0)      (4,0,1)      (7,0,5)           (8,0)|
       0004         0008            0012         |
       (0,0)        (0,1)           (0,5)  8     |
       [3,0]1       [4,1]1          [7,5]1       |
1,2,3,4      5,6,7,8      9,10,11,12        13   |
(3,0,0)      (4,0,1)      (7,0,5)           (8,0)|
       0004         0008              |
       (0,0)        (0,1)  7          |
       [3,0]1       [4,1]1            |
1,2,3,4      5,6,7,8        9,10,11,12|
(3,0,0)      (4,0,1)        (7,0)     |
       0004         0008           |
       (0,0)        (0,1)  7       |
       [3,0]1       [4,1]1         |
1,2,3,4      5,6,7,8        9,10,11|
(3,0,0)      (4,0,1)        (7,0)  |
       0004         0008         |
       (0,0)        (0,1)  7     |
       [3,0]1       [4,1]1       |
1,2,3,4      5,6,7,8        9,10 |
(3,0,0)      (4,0,1)        (7,0)|
       0004         0008         |
       (0,0)        (0,1)  7     |
       [3,0]1       [4,1]1       |
1,2,3,4      5,6,7,8        9    |
(3,0,0)      (4,0,1)        (7,0)|
       0004           |
       (0,0)  4       |
       [3,0]1         |
1,2,3,4        5,6,7,8|
(3,0,0)        (4,0)  |
       0004         |
       (0,0)  4     |
       [3,0]1       |
1,2,3,4        5,6,7|
(3,0,0)        (4,0)|
       0004         |
       (0,0)  4     |
       [3,0]1       |
1,2,3,4        5,6  |
(3,0,0)        (4,0)|
       0004         |
       (0,0)  4     |
       [3,0]1       |
1,2,3,4        5    |
(3,0,0)        (4,0)|
1,2,3,4|
1,2,3|
1,2|
1|
""");

        scDieAreaX = 700; scDieAreaY = 700;
        maxSteps(9_999_999);
        execute();
       }
     };
   }

  static void test_deleteDescending()
   {          test_deleteDescending(true);
              test_deleteDescending(false);
   }

  static void test_deleteRandom32(boolean Ex)
   {sayCurrentTestName();
    final int  N = random_32.length;
    final String saveFile = "/tmp/memory/deleteAscending"+N;

    final Tree t = new Tree(new Build().maxLeafSize(4).maxBranchSize(3).numberOfNodes(N).immediate(Ex))
     {protected void treeCode()
       {if (fileExists(saveFile))
         {loadMemory(saveFile);
         }
        else
         {new ForCount(One, new Int(N+1))
           {void body(Int Index)
             {insert(Index, Index.Mul(11));
              dumpProgramState("AAAA");
             }
           };
         }
        dumpProgramState("BBBB");

        final StringBuilder s = Ex ? printTree() : null;
        final StringBuilder m = new StringBuilder();
        final VerilogArrays.Array a = verilogArrays().new Array("loadRandomKeys", random_32);                           // Create an array of the random keys to be deleted so that the array is accessible from Verilog

        new ForCount(new Int(N))
         {void body(Int Index)
           {final Int k = new Int("Key", Index);

            k.S();                                                                                                      // Load index of item we want
            new I()
             {void        a() {k.targetInt(random_32[Index.i()]); k.setValid();}
              String      v() {return intMemory().writeInt() + " <= "+a.dataRegisterName()+";";}                        // Translate index into key
              boolean trace() {return false;}
             };
            k.TW();                                                                                                     // Write key into variable
            delete(k).ok(k.Mul(11));

             final Int c = usedChainCount();                                                                            // Check used chain counts
             new I()
              {void a()
                {final int i = Index.i(), C = c.i();
                 if (i >=  0 && i <=  7) ok(C, 11);
                 if (i >=  8 && i <= 12) ok(C, 10);
                 if (i >= 13 && i <= 13) ok(C,  9);
                 if (i >= 14 && i <= 14) ok(C,  8);
                 if (i >= 15 && i <= 21) ok(C,  5);
                 if (i >= 22 && i <= 23) ok(C,  4);
                 if (i >= 24 && i <= 26) ok(C,  3);
                 if (i >= 27)            ok(C,  1);
               }
              boolean trace() {return false;}
             };

            if (Ex) s.append(printTree());
            new I() {void a() {m.append(mainMemoryMd5Sum()+"\n");} boolean trace() {return false;}};
            dumpProgramState("BBBB");
           }
         };

        //stop(m);
        ok(()->m, """
e684970c4cad20bcd4e8b2644827949f
095b7d78bfa9163713cdc1fed5153c73
b0b31e335a2834b7900efa515efaf409
00cda4c04c624e58f63667f1764c744a
6b28a259d31fcbe1fc8b4378ab2f080d
a1a3eb091c94898b974506a5e339adaf
f9ed9bce60ddfee1112132c9980171bf
cc04883dba1e8322cece4822f3ad09a4
2ded4bf5816cf2384605bd386018bacd
51f0e74bbd3b3389958c3e154ef5e47c
3b5b1b9059ade4f966ccd1dce67503fb
e733192c3168aef0ef2836cddad12021
6d5293654772aaf7e2b2a51b29636b39
39c6dcc3fc2a73c73df8cc06482ac8bf
5e4bffeb6fb47d260cf06bcbd0192467
28d1cb7c2bea2c2d0f76044b14fdef56
b4a306086d65dcdbe38feefc40944f78
45ea90eefb7fb3336d72a4bc35141353
10004d7ea05179c6bfafcf180ba65d7d
abfa76a7689f82ee8dfa009d924f53ac
9a23e4625bfc592f2a11d18b25dca87a
c6d56b6ffddaf0cafd8e01da48baee46
9161228e06c74bb3174ab0fc3d73411b
4ce1995c0515427ca613a87ff25f8441
d625b7e69e9b3c92f141d217fed0a9ce
1ca18533605d290eb5f6c73a7b51b26f
8622ac422bcd91ece0b1c0711ef6912f
d1f1c6594846eba4eef9de96c4e27298
d254774b8ac8625ceac9bdd96da845ea
c3a0ac9248d993024bd9f459362e0d21
36ae0f3d834fc2451518d70cc73718bd
b6a21f024ade620403c5cd9ff35fe6b7
""");

        //stop(s);
        if (Ex) ok(s, """
                                                          0016                                                                       |
                                                          (0,2)  5                                                                   |
                                                          [9,2]2                                                                     |
       0004          0008             0012                                   0020              0024              0028                |
       (9,0,0)       (9,0,1)          (9,0,5) 8                              (5,0,0)           (5,0,1)           (5,0,5) 2           |
       [3,0]1        [4,1]1           [7,5]1                                 [10,0]1           [6,1]1            [12,5]1             |
1,2,3,4       5,6,7,8       9,10,11,12         13,14,15,16        17,18,19,20       21,22,23,24       25,26,27,28         29,30,31,32|
(3,9,0)       (4,9,1)       (7,9,5)            (8,9)              (10,5,0)          (6,5,1)           (12,5,5)            (2,5)      |
                                                       0016                                                                       |
                                                       (0,2)  5                                                                   |
                                                       [9,2]2                                                                     |
       0004          0008          0011                                   0020              0024              0028                |
       (9,0,0)       (9,0,1)       (9,0,5) 8                              (5,0,0)           (5,0,1)           (5,0,5) 2           |
       [3,0]1        [4,1]1        [7,5]1                                 [10,0]1           [6,1]1            [12,5]1             |
1,2,3,4       5,6,7,8       9,10,11         13,14,15,16        17,18,19,20       21,22,23,24       25,26,27,28         29,30,31,32|
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)              (10,5,0)          (6,5,1)           (12,5,5)            (2,5)      |
                                                       0016                                                                       |
                                                       (0,2)  5                                                                   |
                                                       [9,2]2                                                                     |
       0004          0008          0011                                   0020              0024              0028                |
       (9,0,0)       (9,0,1)       (9,0,5) 8                              (5,0,0)           (5,0,1)           (5,0,5) 2           |
       [3,0]1        [4,1]1        [7,5]1                                 [10,0]1           [6,1]1            [12,5]1             |
1,2,4         5,6,7,8       9,10,11         13,14,15,16        17,18,19,20       21,22,23,24       25,26,27,28         29,30,31,32|
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)              (10,5,0)          (6,5,1)           (12,5,5)            (2,5)      |
                                                       0016                                                                    |
                                                       (0,2)  5                                                                |
                                                       [9,2]2                                                                  |
       0004          0008          0011                                   0020              0024           0028                |
       (9,0,0)       (9,0,1)       (9,0,5) 8                              (5,0,0)           (5,0,1)        (5,0,5) 2           |
       [3,0]1        [4,1]1        [7,5]1                                 [10,0]1           [6,1]1         [12,5]1             |
1,2,4         5,6,7,8       9,10,11         13,14,15,16        17,18,19,20       21,22,23,24       25,26,28         29,30,31,32|
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)              (10,5,0)          (6,5,1)           (12,5,5)         (2,5)      |
                                                       0016                                                                    |
                                                       (0,2)  5                                                                |
                                                       [9,2]2                                                                  |
       0004          0008          0011                                   0020              0024           0028                |
       (9,0,0)       (9,0,1)       (9,0,5) 8                              (5,0,0)           (5,0,1)        (5,0,5) 2           |
       [3,0]1        [4,1]1        [7,5]1                                 [10,0]1           [6,1]1         [12,5]1             |
2,4           5,6,7,8       9,10,11         13,14,15,16        17,18,19,20       21,22,23,24       25,26,28         29,30,31,32|
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)              (10,5,0)          (6,5,1)           (12,5,5)         (2,5)      |
                                                       0016                                                                 |
                                                       (0,2)  5                                                             |
                                                       [9,2]2                                                               |
       0004          0008          0011                                   0020           0024           0028                |
       (9,0,0)       (9,0,1)       (9,0,5) 8                              (5,0,0)        (5,0,1)        (5,0,5) 2           |
       [3,0]1        [4,1]1        [7,5]1                                 [10,0]1        [6,1]1         [12,5]1             |
2,4           5,6,7,8       9,10,11         13,14,15,16        17,18,19,20       21,22,24       25,26,28         29,30,31,32|
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)              (10,5,0)          (6,5,1)        (12,5,5)         (2,5)      |
                                                       0016                                                              |
                                                       (0,2)  5                                                          |
                                                       [9,2]2                                                            |
       0004          0008          0011                                0019           0024           0028                |
       (9,0,0)       (9,0,1)       (9,0,5) 8                           (5,0,0)        (5,0,1)        (5,0,5) 2           |
       [3,0]1        [4,1]1        [7,5]1                              [10,0]1        [6,1]1         [12,5]1             |
2,4           5,6,7,8       9,10,11         13,14,15,16        17,18,19       21,22,24       25,26,28         29,30,31,32|
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)              (10,5,0)       (6,5,1)        (12,5,5)         (2,5)      |
                                                       0016                                                              |
                                                       (0,2)  5                                                          |
                                                       [9,2]2                                                            |
       0004          0007          0011                                0019           0024           0028                |
       (9,0,0)       (9,0,1)       (9,0,5) 8                           (5,0,0)        (5,0,1)        (5,0,5) 2           |
       [3,0]1        [4,1]1        [7,5]1                              [10,0]1        [6,1]1         [12,5]1             |
2,4           5,6,7         9,10,11         13,14,15,16        17,18,19       21,22,24       25,26,28         29,30,31,32|
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)              (10,5,0)       (6,5,1)        (12,5,5)         (2,5)      |
                                                       0016                                                              |
                                                       (0,2)  5                                                          |
                                                       [9,2]2                                                            |
       0004          0007          0011                                0019           0024           0028                |
       (9,0,0)       (9,0,1)       (9,0,5) 8                           (5,0,0)        (5,0,1)        (5,0,5) 2           |
       [3,0]1        [4,1]1        [7,5]1                              [10,0]1        [6,1]1         [12,5]1             |
2,4           5,6,7         9,10,11         13,14,15,16        17,19          21,22,24       25,26,28         29,30,31,32|
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)              (10,5,0)       (6,5,1)        (12,5,5)         (2,5)      |
                                         0016                                                              |
                                         (0,2)  5                                                          |
                                         [9,2]2                                                            |
       0007          0011                                0019           0024           0028                |
       (9,0,1)       (9,0,5) 8                           (5,0,0)        (5,0,1)        (5,0,5) 2           |
       [4,1]1        [7,5]1                              [10,0]1        [6,1]1         [12,5]1             |
4,5,6,7       9,10,11         13,14,15,16        17,19          21,22,24       25,26,28         29,30,31,32|
(4,9,1)       (7,9,5)         (8,9)              (10,5,0)       (6,5,1)        (12,5,5)         (2,5)      |
                                         0016                                                           |
                                         (0,2)  5                                                       |
                                         [9,2]2                                                         |
       0007          0011                                0019           0024           0028             |
       (9,0,1)       (9,0,5) 8                           (5,0,0)        (5,0,1)        (5,0,5) 2        |
       [4,1]1        [7,5]1                              [10,0]1        [6,1]1         [12,5]1          |
4,5,6,7       9,10,11         13,14,15,16        17,19          21,22,24       25,26,28         29,30,32|
(4,9,1)       (7,9,5)         (8,9)              (10,5,0)       (6,5,1)        (12,5,5)         (2,5)   |
                                         0016                                                           |
                                         (0,2)  5                                                       |
                                         [9,2]2                                                         |
       0007          0011                                0019           0024           0028             |
       (9,0,1)       (9,0,5) 8                           (5,0,0)        (5,0,1)        (5,0,5) 2        |
       [4,1]1        [7,5]1                              [10,0]1        [6,1]1         [12,5]1          |
4,5,6,7       9,10,11         13,14,15,16        17,19          21,22,24       26,28            29,30,32|
(4,9,1)       (7,9,5)         (8,9)              (10,5,0)       (6,5,1)        (12,5,5)         (2,5)   |
                                      0015                                                           |
                                      (0,2)  5                                                       |
                                      [9,2]2                                                         |
       0007          0011                             0019           0024           0028             |
       (9,0,1)       (9,0,5) 8                        (5,0,0)        (5,0,1)        (5,0,5) 2        |
       [4,1]1        [7,5]1                           [10,0]1        [6,1]1         [12,5]1          |
4,5,6,7       9,10,11         13,14,15        17,19          21,22,24       26,28            29,30,32|
(4,9,1)       (7,9,5)         (8,9)           (10,5,0)       (6,5,1)        (12,5,5)         (2,5)   |
                                   0015                                                           |
                                   (0,2)  5                                                       |
                                   [9,2]2                                                         |
       0007          0011                          0019           0024           0028             |
       (9,0,1)       (9,0,5) 8                     (5,0,0)        (5,0,1)        (5,0,5) 2        |
       [4,1]1        [7,5]1                        [10,0]1        [6,1]1         [12,5]1          |
4,5,6,7       9,10,11         14,15        17,19          21,22,24       26,28            29,30,32|
(4,9,1)       (7,9,5)         (8,9)        (10,5,0)       (6,5,1)        (12,5,5)         (2,5)   |
                                   0015                                               |
                                   (0,2)  5                                           |
                                   [9,2]2                                             |
       0007          0011                          0019           0024                |
       (9,0,1)       (9,0,5) 8                     (5,0,0)        (5,0,1) 2           |
       [4,1]1        [7,5]1                        [10,0]1        [6,1]1              |
4,5,6,7       9,10,11         14,15        17,19          21,22,24         26,28,29,30|
(4,9,1)       (7,9,5)         (8,9)        (10,5,0)       (6,5,1)          (2,5)      |
                          0015                                               |
                          (0,2)  5                                           |
                          [9,2]2                                             |
       0007                               0019           0024                |
       (9,0,1) 8                          (5,0,0)        (5,0,1) 2           |
       [4,1]1                             [10,0]1        [6,1]1              |
4,5,6,7         9,10,14,15        17,19          21,22,24         26,28,29,30|
(4,9,1)         (8,9)             (10,5,0)       (6,5,1)          (2,5)      |
       0007            0015             0024               |
       (0,0)           (0,1)            (0,5)  2           |
       [4,0]1          [8,1]1           [6,5]1             |
4,5,6,7      9,10,14,15      17,19,22,24        26,28,29,30|
(4,0,0)      (8,0,1)         (6,0,5)            (2,0)      |
       0007            0015             0024               |
       (0,0)           (0,1)            (0,5)  2           |
       [4,0]1          [8,1]1           [6,5]1             |
4,6,7        9,10,14,15      17,19,22,24        26,28,29,30|
(4,0,0)      (8,0,1)         (6,0,5)            (2,0)      |
       0007            0015          0022               |
       (0,0)           (0,1)         (0,5)  2           |
       [4,0]1          [8,1]1        [6,5]1             |
4,6,7        9,10,14,15      17,19,22        26,28,29,30|
(4,0,0)      (8,0,1)         (6,0,5)         (2,0)      |
       0007            0015          0022               |
       (0,0)           (0,1)         (0,5)  2           |
       [4,0]1          [8,1]1        [6,5]1             |
6,7          9,10,14,15      17,19,22        26,28,29,30|
(4,0,0)      (8,0,1)         (6,0,5)         (2,0)      |
       0007         0015          0022               |
       (0,0)        (0,1)         (0,5)  2           |
       [4,0]1       [8,1]1        [6,5]1             |
6,7          9,14,15      17,19,22        26,28,29,30|
(4,0,0)      (8,0,1)      (6,0,5)         (2,0)      |
       0007         0015          0022            |
       (0,0)        (0,1)         (0,5)  2        |
       [4,0]1       [8,1]1        [6,5]1          |
6,7          9,14,15      17,19,22        28,29,30|
(4,0,0)      (8,0,1)      (6,0,5)         (2,0)   |
       0007         0015          0022         |
       (0,0)        (0,1)         (0,5)  2     |
       [4,0]1       [8,1]1        [6,5]1       |
6,7          9,14,15      17,19,22        28,29|
(4,0,0)      (8,0,1)      (6,0,5)         (2,0)|
         0015          0022         |
         (0,1)         (0,5)  2     |
         [8,1]1        [6,5]1       |
6,7,14,15      17,19,22        28,29|
(8,0,1)        (6,0,5)         (2,0)|
       0015          0022         |
       (0,1)         (0,5)  2     |
       [8,1]1        [6,5]1       |
7,14,15      17,19,22        28,29|
(8,0,1)      (6,0,5)         (2,0)|
       0015               |
       (0,1)  2           |
       [8,1]1             |
7,14,15        17,19,22,28|
(8,0,1)        (2,0)      |
       0015            |
       (0,1)  2        |
       [8,1]1          |
7,14,15        19,22,28|
(8,0,1)        (2,0)   |
       0015         |
       (0,1)  2     |
       [8,1]1       |
7,14,15        19,22|
(8,0,1)        (2,0)|
7,14,19,22|
7,19,22|
7,22|
22|
""");

        maxSteps(9_999_999);
        execute();
       }
     };
   }

  static void test_deleteRandom32()
   {          test_deleteRandom32(true);
              test_deleteRandom32(false);
   }

  static void test_update(boolean Ex)
   {sayCurrentTestName();
    final int N = 16;
    final Tree t = new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).immediate(Ex))
     {protected void treeCode()
       {new ForCount(2)
         {void body(Int I)
           {new ForCount(N)
             {void body(Int J)
               {insert(J, J.Inc());
               }
             };
           }
         };
        //stop(mainMemoryMd5Sum());
        ok(()->mainMemoryMd5Sum(), "33ebb7b7e5bcf2cfa3cdab50c92454b1");

        //stop(dumpTree());
        if (Ex) ok(dumpTree(), """
Tree memory dump
Leaf   size   :   25
Branch size   :   36
Node   size   :   64
MaxLeafSize   :    2
MaxBranchSize :    3
KeyMaxSize    :    1
NumberOfNodes :   16
Allocations   :   11
Number of Keys:   16
Height        :    3
Branch         size:   3, count:   1, top:   5, level:   2
 Ref   Key  Data
   1     7     9
Leaf   at:   2 size:   2, count:   2
 Ref   Key  Data
   0    14    15
   1    15    16
Leaf   at:   3 size:   2, count:   2
 Ref   Key  Data
   0     0     1
   1     1     2
Leaf   at:   4 size:   2, count:   2
 Ref   Key  Data
   0     2     3
   1     3     4
Branch at:   5 size:   3, count:   3, top:   2, level:   1
 Ref   Key  Data
   0     9    10
   1    11     6
   2    13    12
Leaf   at:   6 size:   2, count:   2
 Ref   Key  Data
   0    10    11
   1    11    12
Leaf   at:   7 size:   2, count:   2
 Ref   Key  Data
   0     4     5
   1     5     6
Leaf   at:   8 size:   2, count:   2
 Ref   Key  Data
   0     6     7
   1     7     8
Branch at:   9 size:   3, count:   3, top:   8, level:   1
 Ref   Key  Data
   0     1     3
   1     3     4
   2     5     7
Leaf   at:  10 size:   2, count:   2
 Ref   Key  Data
   0     8     9
   1     9    10
Leaf   at:  12 size:   2, count:   2
 Ref   Key  Data
   0    12    13
   1    13    14
""");
        maxSteps(9_999_999);
        execute();
       }
     };
   }

  static void test_update()
   {          test_update(true);
              test_update(false);
   }

  static void test_find(boolean Ex)
   {sayCurrentTestName();
    final int  N = 32;
    final Tree t = new Tree(new Build().maxLeafSize(4).maxBranchSize(3).numberOfNodes(N).immediate(Ex));
    t.new ForCount(t.One, t.new Int(N+1))
     {void body(Int Index)
       {t.insert(Index, Index.Mul(11));
       }
     };

    t.new ForCount(t.new Int(N+2))
     {void body(Int Index)
       {final Bint d = t.find(Index);
        t.new If (d)
         {void Then() {d.ok(Index.Mul(11));}
          void Else() {d.ok(false);}
         };
       }
     };

    t.dumpProgramState("AAAA");
    t.maxSteps(9_999_999);
    t.execute();
   }

  static void test_find()
   {          test_find(true);
              test_find(false);
   }

  static void test_traverse (boolean Ex)
   {sayCurrentTestName();

    final int  N = 16;
    final Tree t = new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).immediate(Ex))
     {protected void treeCode()
       {new Traverse()
         {void traverse(Int Index, Int Key, Int Data, Bit Continue)
           {if (immediate()) stop("Tree should be empty");
           }
         };

         new ForCount(One, new Int(N+1))
         {void body(Int Index)
           {insert(Index.Mul(10), Index.Mul(11));
            dumpProgramState("AAAA");
           }
         };

        //stop(mainMemoryMd5Sum());
        ok(()->mainMemoryMd5Sum(), "a6cb849af739e9ec0006456468c077e5");

        //stop(printTree());
        if (Ex && N == 16) ok(printTree(), """
                                                 0080                                                         |
                                                 (0,2)  5                                                     |
                                                 [9,2]2                                                       |
       0020          0040          0060                          0100          0120           0140            |
       (9,0,0)       (9,0,1)       (9,0,5) 8                     (5,0,0)       (5,0,1)        (5,0,5) 2       |
       [3,0]1        [4,1]1        [7,5]1                        [10,0]1       [6,1]1         [12,5]1         |
10,20         30,40         50,60           70,80        90,100         110,120       130,140          150,160|
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)        (10,5,0)       (6,5,1)       (12,5,5)         (2,5)  |
""");

        new Traverse()
         {void traverse(Int Index, Int Key, Int Data, Bit Continue)
           {Key .ok(Index.Add(1).mul(10));
            Data.ok(Index.Add(1).mul(11));
            Continue.set();
           }
         };

        freeAllLocks();
        maxSteps(9_999_999);
        execute();
       }
     };
   }

  static void test_traverse ()
   {          test_traverse(true);
              test_traverse(false);
   }

  static void test_csFind()
   {sayCurrentTestName();
    final int N = 32;
    final String saveFile = "/tmp/memory/test_csFind"+N;

    if (!fileExists(saveFile))
     {final Tree t = new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).immediate(true))
       {protected void treeCode()
         {new ForCount(One, new Int(N+1))
           {void body(Int Index)
             {insert(Index, Index.Mul(11));
             }
           };
          find(new Int(0)).valid().ok(false);
          new ForCount(One, new Int(N+1))
           {void body(Int Index)
             {find(Index).i().ok(Index.Mul(11));
             }
           };
          dumpMemory(saveFile);
          maxSteps(9_999_999);
          execute();
         }
       };
     }

    if (!onServer())
     {new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).cs(!true).immediate(!false).memoryFile(saveFile))
       {protected void treeCode()
         {say("AAAA", printTree());
         }
       };
     }

    if (true) new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).cs(true).immediate(false).memoryFile(saveFile))
     {protected void treeCode()
       {final Bint d = find(new Int(0));
        d.valid().ok(false);
        find(new Int(0)).valid().ok(false);
        new ForCount(One, new Int(N+1))
         {void body(Int Index)
           {find(Index).i().ok(Index.Mul(11));
            new I() {void a() {ok(countLocks(), 1);} boolean trace() {return false;}};
            freeAllLocks();                                                                                             // Free all locks acquired during find
           }
         };
        maxSteps(9_999_999);
        execute();
       }
     };
   }

  static void test_csInsertAscending()
   {sayCurrentTestName();
    final int N = 32;
    final String saveFile    = "/tmp/memory/test_csInsertAscending"+N;
    final String resultsFile = "/tmp/memory/test_csInsertAscending_results"+N;

    if (!fileExists(saveFile))                                                                                          // Set up tree
     {final Tree t = new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).cs(false).immediate(true))   // Create a server initialization file
       {protected void treeCode()
         {dumpMainMemory(saveFile);
         }
       };
     }

    if (true) new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).cs(true).immediate(false).memoryFile(saveFile))
     {protected void treeCode()
       {new ForCount(One, new Int(N+1))
         {void body(Int Index)
           {insert(Index, Index.Mul(11));
            count().ok(Index);
            new I() {void a() {ok(countLocks(), 1); } boolean trace() {return false;}};
            freeAllLocks();
           }
         };
        dumpMainMemory(resultsFile);
        maxSteps(9_999_999);
        execute();
       }
     };

    new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).cs(!true).immediate(!false).memoryFile(resultsFile))
     {protected void treeCode()
       {if (N == 4) ok(printTree(), """
       0002         |
       (0,4)  2     |
       [3,4]1       |
1,2            3,4  |
(3,0,4)        (2,0)|
""");
        else if (N == 8) ok(printTree(), """
       0002         0004         0006         |
       (0,0)        (0,2)        (0,4)  2     |
       [3,0]1       [4,2]1       [7,4]1       |
1,2          3,4          5,6            7,8  |
(3,0,0)      (4,0,2)      (7,0,4)        (2,0)|
""");
        else if (N == 12) ok(printTree(), """
                                                 0008                          |
                                                 (0,4)  5                      |
                                                 [9,4]2                        |
       0002          0004          0006                          0010          |
       (9,0,0)       (9,0,2)       (9,0,4) 8                     (5,0,4) 2     |
       [3,0]1        [4,2]1        [7,4]1                        [10,4]1       |
1,2           3,4           5,6             7,8          9,10             11,12|
(3,9,0)       (4,9,2)       (7,9,4)         (8,9)        (10,5,4)         (2,5)|
""");
        else if (N == 16) ok(printTree(), """
                                                 0008                                                       |
                                                 (0,2)  5                                                   |
                                                 [9,2]2                                                     |
       0002          0004          0006                          0010          0012           0014          |
       (9,0,0)       (9,0,2)       (9,0,4) 8                     (5,0,0)       (5,0,2)        (5,0,4) 2     |
       [3,0]1        [4,2]1        [7,4]1                        [10,0]1       [6,2]1         [12,4]1       |
1,2           3,4           5,6             7,8          9,10           11,12         13,14            15,16|
(3,9,0)       (4,9,2)       (7,9,4)         (8,9)        (10,5,0)       (6,5,2)       (12,5,4)         (2,5)|
""");
        else if (N == 32) ok(printTree(), """
                                                 0008                                                              0016                                                                0024                                                         |
                                                 (0,0)                                                             (0,1)                                                               (0,5)   5                                                    |
                                                 [9,0]2                                                            [14,1]2                                                             [21,5]2                                                      |
       0002          0004          0006                         0010            0012             0014                              0018             0020             0022                               0026           0028           0030          |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
1,2           3,4           5,6             7,8        9,10             11,12           13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
""");
        else stop(printTree());
       }
     };
   }

  static void test_csInsertDescending()
   {sayCurrentTestName();
    final int N = 32;
    final String saveFile    = "/tmp/memory/test_csInsertDescending"+N;
    final String resultsFile = "/tmp/memory/test_csInsertDescending_results"+N;

    if (!fileExists(saveFile))                                                                                          // Set up tree
     {final Tree t = new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).cs(false).immediate(true))   // Create a server initialization file
       {protected void treeCode()
         {dumpMainMemory(saveFile);
         }
       };
     }

    if (true) new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).cs(true).immediate(false).memoryFile(saveFile))
     {protected void treeCode()
       {new ForCount(One, new Int(N+1))
         {void body(Int Index)
           {final Int k = new Int(N+1).Sub(Index);
            insert(Index, Index.Mul(11));
            count().ok(Index);
            new I() {void a() {ok(countLocks(), 1); } boolean trace() {return false;}};
            freeAllLocks();
           }
         };
        count().ok(N);
        dumpMainMemory(resultsFile);
        maxSteps(9_999_999);
        execute();
       }
     };

    new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).cs(!true).immediate(!false).memoryFile(resultsFile))
     {protected void treeCode()
       {if (N == 4) ok(printTree(), """
       0002         |
       (0,4)  2     |
       [3,4]1       |
1,2            3,4  |
(3,0,4)        (2,0)|
""");
        else if (N == 8) ok(printTree(), """
       0002         0004         0006         |
       (0,0)        (0,2)        (0,4)  2     |
       [3,0]1       [4,2]1       [7,4]1       |
1,2          3,4          5,6            7,8  |
(3,0,0)      (4,0,2)      (7,0,4)        (2,0)|
""");
        else if (N == 12) ok(printTree(), """
                                                 0008                          |
                                                 (0,4)  5                      |
                                                 [9,4]2                        |
       0002          0004          0006                          0010          |
       (9,0,0)       (9,0,2)       (9,0,4) 8                     (5,0,4) 2     |
       [3,0]1        [4,2]1        [7,4]1                        [10,4]1       |
1,2           3,4           5,6             7,8          9,10             11,12|
(3,9,0)       (4,9,2)       (7,9,4)         (8,9)        (10,5,4)         (2,5)|
""");
        else if (N == 16) ok(printTree(), """
                                                 0008                                                       |
                                                 (0,2)  5                                                   |
                                                 [9,2]2                                                     |
       0002          0004          0006                          0010          0012           0014          |
       (9,0,0)       (9,0,2)       (9,0,4) 8                     (5,0,0)       (5,0,2)        (5,0,4) 2     |
       [3,0]1        [4,2]1        [7,4]1                        [10,0]1       [6,2]1         [12,4]1       |
1,2           3,4           5,6             7,8          9,10           11,12         13,14            15,16|
(3,9,0)       (4,9,2)       (7,9,4)         (8,9)        (10,5,0)       (6,5,2)       (12,5,4)         (2,5)|
""");
        else if (N == 32) ok(printTree(), """
                                                 0008                                                              0016                                                                0024                                                         |
                                                 (0,0)                                                             (0,1)                                                               (0,5)   5                                                    |
                                                 [9,0]2                                                            [14,1]2                                                             [21,5]2                                                      |
       0002          0004          0006                         0010            0012             0014                              0018             0020             0022                               0026           0028           0030          |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
1,2           3,4           5,6             7,8        9,10             11,12           13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
""");
        else stop(printTree());
       }
     };
   }

  static void test_csInsertRandom()
   {sayCurrentTestName();
    final int N = 32;
    final String saveFile    = "/tmp/memory/test_csInsertRandom"+N;
    final String resultsFile = "/tmp/memory/test_csInsertRandom_results"+N;

    if (!fileExists(saveFile))                                                                                          // Set up tree
     {final Tree t = new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).cs(false).immediate(true))   // Create a server initialization file
       {protected void treeCode()
         {dumpMainMemory(saveFile);
         }
       };
     }

    if (true) new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).cs(true).immediate(false).memoryFile(saveFile))
     {protected void treeCode()
       {final VerilogArrays.Array a = verilogArrays().new Array("loadRandomKeys", random_32);                           // Create an array of the random keys to be deleted so that the array is accessible from Verilog

        new ForCount(One, new Int(N+1))
         {void body(Int Index)
           {final Int k = new Int("Key", Index);

            k.S();                                                                                                      // Load index of item we want
            new I()
             {void        a() {k.targetInt(random_32[Index.i()-1]); k.setValid();}
              String      v() {return intMemory().writeInt() + " <= "+a.dataRegisterName()+";";}                        // Translate index into key
              boolean trace() {return false;}
             };
            k.TW();                                                                                                     // Write key into variable

            final Int d = k.Mul(11);
            insert(k, d);
            count().ok(Index);
            new I() {void a() {ok(countLocks(), 1); } boolean trace() {return false;}};
            freeAllLocks();
           }
         };
        dumpMainMemory(resultsFile);
        maxSteps(9_999_999);
        execute();
        //ok(ints.size(),  49_833);                                                                                     // 2026/12/10
        //ok(code.size(), 992_985);
       }
     };

    new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).cs(!true).immediate(!false).memoryFile(resultsFile))
     {protected void treeCode()
       {ok(printTree(), """
                                                                                                                0012                                                                                                                                                                                                            |
                                                                                                                (0,3)   17                                                                                                                                                                                                      |
                                                                                                                [16,3]3                                                                                                                                                                                                         |
                         0003                                                  0008                                                                                                      0018                                                0023                              0027                                             |
                         (16,0,0)                                              (16,0,2) 4                                                                                                (17,0,1)                                            (17,0,2)                          (17,0,4) 5                                       |
                         [25,0]2                                               [20,2]2                                                                                                   [23,1]2                                             [27,2]2                           [18,4]2                                          |
        0001                              0005              0006                                 0010                              0013             0015              0016                                0020              0021                              0025                               0029            0030           |
        (25,16,0) 1                       (20,16,2)         (20,16,4) 12                         (4,16,0) 3                        (23,17,1)        (23,17,2)         (23,17,4) 14                        (27,17,2)         (27,17,4) 8                       (18,17,2) 9                        (5,17,0)        (5,17,2) 2     |
        [6,0]1                            [15,2]1           [26,4]1                              [21,0]1                           [24,1]1          [7,2]1            [10,4]1                             [13,2]1           [28,4]1                           [11,2]1                            [22,0]1         [19,2]1        |
1                  2,3           4,5               6                    7,8              9,10              11,12          13                14,15            16                   17,18          19,20             21                  22,23         24,25               26,27           28,29           30                31,32|
(6,25,0)           (1,25)        (15,20,2)         (26,20,4)            (12,20)          (21,4,0)          (3,4)          (24,23,1)         (7,23,2)         (10,23,4)            (14,23)        (13,27,2)         (28,27,4)           (8,27)        (11,18,2)           (9,18)          (22,5,0)        (19,5,2)          (2,5)|
""");
        //stop(showTree());
        ok(showTree(), """
                                            0012                                                                                            |
        0003               0008                                           0018                    0023              0027                    |
 0001          0005 0006           0010           0013     0015  0016              0020  0021              0025              0029  0030     |
1    2,3    4,5    6    7,8    9,10    11,12    13    14,15    16    17,18    19,20    21    22,23    24,25    26,27    28,29    30    31,32|
""");
       }
     };
   }

  static void test_csDeleteAscending()
   {sayCurrentTestName();
    final int    N = 32;
    final String F = "/tmp/memory/test_csDeleteAscending_local_" +N+"_";
    final String f = "/tmp/memory/test_csDeleteAscending_remote_"+N+"_";

    if (!fileExists(F+0))                                                                                               // Without this "if" the block gets executed in every server as well which is too much
     {final Tree t = new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).cs(false).immediate(true))
       {protected void treeCode()
         {new ForCount(One, new Int(N+1))
           {void body(Int Index)
             {insert(Index, Index.Mul(11));
             }
           };

          find(new Int(0)).valid().ok(false);                                                                           // Save trees
          dumpMainMemory(F, new Int("FileNo").set(0));
          new ForCount(One, new Int(N+1))
           {void body(Int Index)
             {delete(Index).i().ok(Index.Mul(11));
              dumpMainMemory(F, Index);
             }
           };
         }
       };
     }

    if (!onServer())                                                                                                    // Otherwise it will be printed on every server as well
     {new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).cs(!true).immediate(true).memoryFile(F+0))
       {protected void treeCode()
         {/*say("PPPP", printTree(), remoteExecutionMode(),  remoteExecutionArea());*/
         }
       };
     }


    if (true) new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).cs(true).immediate(false).memoryFile(F+0))
     {protected void treeCode()
       {dumpMainMemory(f, new Int("FileNo").set(0));
        new ForCount(One, new Int("FileNo").set(N+1))
         {void body(Int Index)
           {final Bint d = delete(Index);
            count().ok(new Int("count").set(N).sub(Index));
            d.i().ok(Index.Mul(11));
            new I() {void a() {ok(countLocks(), 0); } boolean trace() {return false;}};

            dumpMainMemory(f, Index);
           }
         };
        maxSteps(9_999_999);
        execute();
       }
     };

    final StringBuilder s = new StringBuilder();
    for(int i = 0; i <= N; ++i)
     {new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).memoryFile(f+i))
       {protected void treeCode()
         {s.append(printTree());
          execute();
         }
       };
     }

    if (N == 16) ok(s, """
                                                 0008                                                       |
                                                 (0,2)  5                                                   |
                                                 [9,2]2                                                     |
       0002          0004          0006                          0010          0012           0014          |
       (9,0,0)       (9,0,2)       (9,0,4) 8                     (5,0,0)       (5,0,2)        (5,0,4) 2     |
       [3,0]1        [4,2]1        [7,4]1                        [10,0]1       [6,2]1         [12,4]1       |
1,2           3,4           5,6             7,8          9,10           11,12         13,14            15,16|
(3,9,0)       (4,9,2)       (7,9,4)         (8,9)        (10,5,0)       (6,5,2)       (12,5,4)         (2,5)|
                                                 0008                                                       |
                                                 (0,2)  5                                                   |
                                                 [9,2]2                                                     |
       0002          0004          0006                          0010          0012           0014          |
       (9,0,0)       (9,0,2)       (9,0,4) 8                     (5,0,0)       (5,0,2)        (5,0,4) 2     |
       [3,0]1        [4,2]1        [7,4]1                        [10,0]1       [6,2]1         [12,4]1       |
2             3,4           5,6             7,8          9,10           11,12         13,14            15,16|
(3,9,0)       (4,9,2)       (7,9,4)         (8,9)        (10,5,0)       (6,5,2)       (12,5,4)         (2,5)|
                                   0008                                                       |
                                   (0,2)  5                                                   |
                                   [9,2]2                                                     |
       0004          0006                          0010          0012           0014          |
       (9,0,2)       (9,0,4) 8                     (5,0,0)       (5,0,2)        (5,0,4) 2     |
       [4,2]1        [7,4]1                        [10,0]1       [6,2]1         [12,4]1       |
3,4           5,6             7,8          9,10           11,12         13,14            15,16|
(4,9,2)       (7,9,4)         (8,9)        (10,5,0)       (6,5,2)       (12,5,4)         (2,5)|
                                   0008                                                       |
                                   (0,2)  5                                                   |
                                   [9,2]2                                                     |
       0004          0006                          0010          0012           0014          |
       (9,0,2)       (9,0,4) 8                     (5,0,0)       (5,0,2)        (5,0,4) 2     |
       [4,2]1        [7,4]1                        [10,0]1       [6,2]1         [12,4]1       |
4             5,6             7,8          9,10           11,12         13,14            15,16|
(4,9,2)       (7,9,4)         (8,9)        (10,5,0)       (6,5,2)       (12,5,4)         (2,5)|
                     0008                                                       |
                     (0,2)  5                                                   |
                     [9,2]2                                                     |
       0006                          0010          0012           0014          |
       (9,0,4) 8                     (5,0,0)       (5,0,2)        (5,0,4) 2     |
       [7,4]1                        [10,0]1       [6,2]1         [12,4]1       |
5,6             7,8          9,10           11,12         13,14            15,16|
(7,9,4)         (8,9)        (10,5,0)       (6,5,2)       (12,5,4)         (2,5)|
                     0008                                                       |
                     (0,2)  5                                                   |
                     [9,2]2                                                     |
       0006                          0010          0012           0014          |
       (9,0,4) 8                     (5,0,0)       (5,0,2)        (5,0,4) 2     |
       [7,4]1                        [10,0]1       [6,2]1         [12,4]1       |
6               7,8          9,10           11,12         13,14            15,16|
(7,9,4)         (8,9)        (10,5,0)       (6,5,2)       (12,5,4)         (2,5)|
       0008                                                       |
       (0,2)  5                                                   |
       [9,2]2                                                     |
                       0010          0012           0014          |
 8                     (5,0,0)       (5,0,2)        (5,0,4) 2     |
                       [10,0]1       [6,2]1         [12,4]1       |
  7,8          9,10           11,12         13,14            15,16|
  (8,9)        (10,5,0)       (6,5,2)       (12,5,4)         (2,5)|
       0008                                                       |
       (0,2)  5                                                   |
       [9,2]2                                                     |
                       0010          0012           0014          |
 8                     (5,0,0)       (5,0,2)        (5,0,4) 2     |
                       [10,0]1       [6,2]1         [12,4]1       |
  8            9,10           11,12         13,14            15,16|
  (8,9)        (10,5,0)       (6,5,2)       (12,5,4)         (2,5)|
        0010          0012          0014          |
        (0,0)         (0,2)         (0,4)   2     |
        [10,0]1       [6,2]1        [12,4]1       |
9,10           11,12        13,14            15,16|
(10,0,0)       (6,0,2)      (12,0,4)         (2,0)|
        0010          0012          0014          |
        (0,0)         (0,2)         (0,4)   2     |
        [10,0]1       [6,2]1        [12,4]1       |
10             11,12        13,14            15,16|
(10,0,0)       (6,0,2)      (12,0,4)         (2,0)|
       0012          0014          |
       (0,2)         (0,4)   2     |
       [6,2]1        [12,4]1       |
11,12        13,14            15,16|
(6,0,2)      (12,0,4)         (2,0)|
       0012          0014          |
       (0,2)         (0,4)   2     |
       [6,2]1        [12,4]1       |
12           13,14            15,16|
(6,0,2)      (12,0,4)         (2,0)|
        0014          |
        (0,4)   2     |
        [12,4]1       |
13,14            15,16|
(12,0,4)         (2,0)|
        0014          |
        (0,4)   2     |
        [12,4]1       |
14               15,16|
(12,0,4)         (2,0)|
15,16|
16|
""");
    else if (N == 32) ok(s, """
                                                 0008                                                              0016                                                                0024                                                         |
                                                 (0,0)                                                             (0,1)                                                               (0,5)   5                                                    |
                                                 [9,0]2                                                            [14,1]2                                                             [21,5]2                                                      |
       0002          0004          0006                         0010            0012             0014                              0018             0020             0022                               0026           0028           0030          |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
1,2           3,4           5,6             7,8        9,10             11,12           13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                                 0008                                                              0016                                                                0024                                                         |
                                                 (0,0)                                                             (0,1)                                                               (0,5)   5                                                    |
                                                 [9,0]2                                                            [14,1]2                                                             [21,5]2                                                      |
       0002          0004          0006                         0010            0012             0014                              0018             0020             0022                               0026           0028           0030          |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
2             3,4           5,6             7,8        9,10             11,12           13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                   0008                                                              0016                                                                0024                                                         |
                                   (0,0)                                                             (0,1)                                                               (0,5)   5                                                    |
                                   [9,0]2                                                            [14,1]2                                                             [21,5]2                                                      |
       0004          0006                         0010            0012             0014                              0018             0020             0022                               0026           0028           0030          |
       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
3,4           5,6             7,8        9,10             11,12           13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                   0008                                                              0016                                                                0024                                                         |
                                   (0,0)                                                             (0,1)                                                               (0,5)   5                                                    |
                                   [9,0]2                                                            [14,1]2                                                             [21,5]2                                                      |
       0004          0006                         0010            0012             0014                              0018             0020             0022                               0026           0028           0030          |
       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
4             5,6             7,8        9,10             11,12           13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                     0008                                                              0016                                                                0024                                                         |
                     (0,0)                                                             (0,1)                                                               (0,5)   5                                                    |
                     [9,0]2                                                            [14,1]2                                                             [21,5]2                                                      |
       0006                         0010            0012             0014                              0018             0020             0022                               0026           0028           0030          |
       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
5,6             7,8        9,10             11,12           13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                     0008                                                              0016                                                                0024                                                         |
                     (0,0)                                                             (0,1)                                                               (0,5)   5                                                    |
                     [9,0]2                                                            [14,1]2                                                             [21,5]2                                                      |
       0006                         0010            0012             0014                              0018             0020             0022                               0026           0028           0030          |
       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
6               7,8        9,10             11,12           13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
       0008                                                              0016                                                                0024                                                         |
       (0,0)                                                             (0,1)                                                               (0,5)   5                                                    |
       [9,0]2                                                            [14,1]2                                                             [21,5]2                                                      |
                      0010            0012             0014                              0018             0020             0022                               0026           0028           0030          |
 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
                      [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
  7,8        9,10             11,12           13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
  (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
       0008                                                              0016                                                                0024                                                         |
       (0,0)                                                             (0,1)                                                               (0,5)   5                                                    |
       [9,0]2                                                            [14,1]2                                                             [21,5]2                                                      |
                      0010            0012             0014                              0018             0020             0022                               0026           0028           0030          |
 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
                      [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
  8          9,10             11,12           13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
  (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                                            0016                                                                0024                                                         |
                                                            (0,1)                                                               (0,5)   5                                                    |
                                                            [14,1]2                                                             [21,5]2                                                      |
         0010            0012             0014                              0018             0020             0022                               0026           0028           0030          |
         (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
         [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
9,10             11,12           13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                                            0016                                                                0024                                                         |
                                                            (0,1)                                                               (0,5)   5                                                    |
                                                            [14,1]2                                                             [21,5]2                                                      |
         0010            0012             0014                              0018             0020             0022                               0026           0028           0030          |
         (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
         [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
10               11,12           13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                           0016                                                                0024                                                         |
                                           (0,1)                                                               (0,5)   5                                                    |
                                           [14,1]2                                                             [21,5]2                                                      |
        0012             0014                              0018             0020             0022                               0026           0028           0030          |
        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
        [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
11,12           13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                           0016                                                                0024                                                         |
                                           (0,1)                                                               (0,5)   5                                                    |
                                           [14,1]2                                                             [21,5]2                                                      |
        0012             0014                              0018             0020             0022                               0026           0028           0030          |
        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
        [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
12              13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                           0016                                                                0024                                                         |
                           (0,1)                                                               (0,5)   5                                                    |
                           [14,1]2                                                             [21,5]2                                                      |
         0014                              0018             0020             0022                               0026           0028           0030          |
         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
         [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                           0016                                                                0024                                                         |
                           (0,1)                                                               (0,5)   5                                                    |
                           [14,1]2                                                             [21,5]2                                                      |
         0014                              0018             0020             0022                               0026           0028           0030          |
         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
         [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
14                  15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
          0016                                                                0024                                                         |
          (0,1)                                                               (0,5)   5                                                    |
          [14,1]2                                                             [21,5]2                                                      |
                          0018             0020             0022                               0026           0028           0030          |
 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
                          [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
   15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
   (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
          0016                                                                0024                                                         |
          (0,1)                                                               (0,5)   5                                                    |
          [14,1]2                                                             [21,5]2                                                      |
                          0018             0020             0022                               0026           0028           0030          |
 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
                          [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
   16            17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
   (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                                             0024                                                         |
                                                             (0,5)   5                                                    |
                                                             [21,5]2                                                      |
         0018             0020             0022                               0026           0028           0030          |
         (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
         [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                                             0024                                                         |
                                                             (0,5)   5                                                    |
                                                             [21,5]2                                                      |
         0018             0020             0022                               0026           0028           0030          |
         (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
         [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
18               19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                            0024                                                         |
                                            (0,5)   5                                                    |
                                            [21,5]2                                                      |
         0020             0022                               0026           0028           0030          |
         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
         [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                            0024                                                         |
                                            (0,5)   5                                                    |
                                            [21,5]2                                                      |
         0020             0022                               0026           0028           0030          |
         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
         [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
20               21,22               23,24           25,26          27,28          29,30            31,32|
(11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                           0024                                                         |
                           (0,5)   5                                                    |
                           [21,5]2                                                      |
         0022                               0026           0028           0030          |
         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
         [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
21,22               23,24           25,26          27,28          29,30            31,32|
(17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                           0024                                                         |
                           (0,5)   5                                                    |
                           [21,5]2                                                      |
         0022                               0026           0028           0030          |
         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
         [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
22                  23,24           25,26          27,28          29,30            31,32|
(17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
          0024                                                         |
          (0,5)   5                                                    |
          [21,5]2                                                      |
                           0026           0028           0030          |
 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
                           [22,0]1        [16,1]1        [24,5]1       |
   23,24           25,26          27,28          29,30            31,32|
   (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
          0024                                                         |
          (0,5)   5                                                    |
          [21,5]2                                                      |
                           0026           0028           0030          |
 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
                           [22,0]1        [16,1]1        [24,5]1       |
   24              25,26          27,28          29,30            31,32|
   (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
        0026           0028           0030          |
        (0,0)          (0,1)          (0,5)   2     |
        [22,0]1        [16,1]1        [24,5]1       |
25,26          27,28          29,30            31,32|
(22,0,0)       (16,0,1)       (24,0,5)         (2,0)|
        0026           0028           0030          |
        (0,0)          (0,1)          (0,5)   2     |
        [22,0]1        [16,1]1        [24,5]1       |
26             27,28          29,30            31,32|
(22,0,0)       (16,0,1)       (24,0,5)         (2,0)|
        0028           0030          |
        (0,1)          (0,5)   2     |
        [16,1]1        [24,5]1       |
27,28          29,30            31,32|
(16,0,1)       (24,0,5)         (2,0)|
        0028           0030          |
        (0,1)          (0,5)   2     |
        [16,1]1        [24,5]1       |
28             29,30            31,32|
(16,0,1)       (24,0,5)         (2,0)|
        0030          |
        (0,5)   2     |
        [24,5]1       |
29,30            31,32|
(24,0,5)         (2,0)|
        0030          |
        (0,5)   2     |
        [24,5]1       |
30               31,32|
(24,0,5)         (2,0)|
31,32|
32|
""");
    else say(s);
   }

  static void test_csDeleteDescending()
   {sayCurrentTestName();
    final int    N = 32;
    final String F = "/tmp/memory/test_csDeleteDescending_local_" +N+"_";
    final String f = "/tmp/memory/test_csDeleteDescending_remote_"+N+"_";

    if (!fileExists(F+0))                                                                                               // Without this "if" the block gets executed in every server as well which is too much
     {new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).cs(false).immediate(true))
       {protected void treeCode()
         {new ForCount(One, new Int(N+1))
           {void body(Int Index)
             {insert(Index, Index.Mul(11));
             }
           };

          find(new Int(0)).valid().ok(false);                                                                           // Save trees
          dumpMainMemory(F, new Int("FileNo").set(0));
          new ForCount(One, new Int(N+1))
           {void body(Int Index)
             {delete(Index).i().ok(Index.Mul(11));
              count().ok(new Int("count").set(N).sub(Index));
              new I() {void a() {ok(countLocks(), 0); } boolean trace() {return false;}};
              dumpMainMemory(F, Index);
             }
           };
         }
       };
     }

    if (!onServer())                                                                                                    // Otherwise it will be printed on every server as well
     {new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).cs(!true).immediate(true).memoryFile(F+0))
       {protected void treeCode()
         {//say("PPPP", printTree());
         }
       };
     }


    if (true) new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).cs(true).immediate(false).memoryFile(F+0))
     {protected void treeCode()
       {dumpMainMemory(f, new Int("FileNo").set(0));
        new ForCount(One, new Int("FileNo").set(N+1))
         {void body(Int Index)
           {final Int k = new Int(N).Sub(Index).inc();
            final Bint d = delete(k);
            d.i().ok(k.Mul(11));

            count().ok(new Int("count").set(N).sub(Index));
            dumpMainMemory(f, Index);
           }
         };
        maxSteps(9_999_999);
        execute();
        //say("AAAA", printTree());
       }
     };

    final StringBuilder s = new StringBuilder();
    for(int i = 0; i <= N; ++i)
     {new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).memoryFile(f+i))
       {protected void treeCode()
         {s.append(printTree());
          execute();
         }
       };
     }
    if (N == 16) ok(s, """
                                                 0008                                                       |
                                                 (0,2)  5                                                   |
                                                 [9,2]2                                                     |
       0002          0004          0006                          0010          0012           0014          |
       (9,0,0)       (9,0,2)       (9,0,4) 8                     (5,0,0)       (5,0,2)        (5,0,4) 2     |
       [3,0]1        [4,2]1        [7,4]1                        [10,0]1       [6,2]1         [12,4]1       |
1,2           3,4           5,6             7,8          9,10           11,12         13,14            15,16|
(3,9,0)       (4,9,2)       (7,9,4)         (8,9)        (10,5,0)       (6,5,2)       (12,5,4)         (2,5)|
                                                 0008                                                       |
                                                 (0,2)  5                                                   |
                                                 [9,2]2                                                     |
       0002          0004          0006                          0010          0012           0014          |
       (9,0,0)       (9,0,2)       (9,0,4) 8                     (5,0,0)       (5,0,2)        (5,0,4) 2     |
       [3,0]1        [4,2]1        [7,4]1                        [10,0]1       [6,2]1         [12,4]1       |
1,2           3,4           5,6             7,8          9,10           11,12         13,14            15   |
(3,9,0)       (4,9,2)       (7,9,4)         (8,9)        (10,5,0)       (6,5,2)       (12,5,4)         (2,5)|
                                                 0008                                          |
                                                 (0,2)  5                                      |
                                                 [9,2]2                                        |
       0002          0004          0006                          0010          0012            |
       (9,0,0)       (9,0,2)       (9,0,4) 8                     (5,0,0)       (5,0,2) 12      |
       [3,0]1        [4,2]1        [7,4]1                        [10,0]1       [6,2]1          |
1,2           3,4           5,6             7,8          9,10           11,12            13,14 |
(3,9,0)       (4,9,2)       (7,9,4)         (8,9)        (10,5,0)       (6,5,2)          (12,5)|
                                                 0008                                          |
                                                 (0,2)  5                                      |
                                                 [9,2]2                                        |
       0002          0004          0006                          0010          0012            |
       (9,0,0)       (9,0,2)       (9,0,4) 8                     (5,0,0)       (5,0,2) 12      |
       [3,0]1        [4,2]1        [7,4]1                        [10,0]1       [6,2]1          |
1,2           3,4           5,6             7,8          9,10           11,12            13    |
(3,9,0)       (4,9,2)       (7,9,4)         (8,9)        (10,5,0)       (6,5,2)          (12,5)|
                                                 0008                          |
                                                 (0,2)  5                      |
                                                 [9,2]2                        |
       0002          0004          0006                          0010          |
       (9,0,0)       (9,0,2)       (9,0,4) 8                     (5,0,0) 6     |
       [3,0]1        [4,2]1        [7,4]1                        [10,0]1       |
1,2           3,4           5,6             7,8          9,10             11,12|
(3,9,0)       (4,9,2)       (7,9,4)         (8,9)        (10,5,0)         (6,5)|
                                                 0008                          |
                                                 (0,2)  5                      |
                                                 [9,2]2                        |
       0002          0004          0006                          0010          |
       (9,0,0)       (9,0,2)       (9,0,4) 8                     (5,0,0) 6     |
       [3,0]1        [4,2]1        [7,4]1                        [10,0]1       |
1,2           3,4           5,6             7,8          9,10             11   |
(3,9,0)       (4,9,2)       (7,9,4)         (8,9)        (10,5,0)         (6,5)|
                                                 0008             |
                                                 (0,2)  5         |
                                                 [9,2]2           |
       0002          0004          0006                           |
       (9,0,0)       (9,0,2)       (9,0,4) 8              10      |
       [3,0]1        [4,2]1        [7,4]1                         |
1,2           3,4           5,6             7,8             9,10  |
(3,9,0)       (4,9,2)       (7,9,4)         (8,9)           (10,5)|
                                                 0008             |
                                                 (0,2)  5         |
                                                 [9,2]2           |
       0002          0004          0006                           |
       (9,0,0)       (9,0,2)       (9,0,4) 8              10      |
       [3,0]1        [4,2]1        [7,4]1                         |
1,2           3,4           5,6             7,8             9     |
(3,9,0)       (4,9,2)       (7,9,4)         (8,9)           (10,5)|
       0002         0004         0006         |
       (0,0)        (0,2)        (0,4)  8     |
       [3,0]1       [4,2]1       [7,4]1       |
1,2          3,4          5,6            7,8  |
(3,0,0)      (4,0,2)      (7,0,4)        (8,0)|
       0002         0004         0006         |
       (0,0)        (0,2)        (0,4)  8     |
       [3,0]1       [4,2]1       [7,4]1       |
1,2          3,4          5,6            7    |
(3,0,0)      (4,0,2)      (7,0,4)        (8,0)|
       0002         0004         |
       (0,0)        (0,2)  7     |
       [3,0]1       [4,2]1       |
1,2          3,4            5,6  |
(3,0,0)      (4,0,2)        (7,0)|
       0002         0004         |
       (0,0)        (0,2)  7     |
       [3,0]1       [4,2]1       |
1,2          3,4            5    |
(3,0,0)      (4,0,2)        (7,0)|
       0002         |
       (0,0)  4     |
       [3,0]1       |
1,2            3,4  |
(3,0,0)        (4,0)|
       0002         |
       (0,0)  4     |
       [3,0]1       |
1,2            3    |
(3,0,0)        (4,0)|
1,2|
1|
""");
    if (N == 32) ok(s, """
                                                 0008                                                              0016                                                                0024                                                         |
                                                 (0,0)                                                             (0,1)                                                               (0,5)   5                                                    |
                                                 [9,0]2                                                            [14,1]2                                                             [21,5]2                                                      |
       0002          0004          0006                         0010            0012             0014                              0018             0020             0022                               0026           0028           0030          |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
1,2           3,4           5,6             7,8        9,10             11,12           13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                                 0008                                                              0016                                                                0024                                                         |
                                                 (0,0)                                                             (0,1)                                                               (0,5)   5                                                    |
                                                 [9,0]2                                                            [14,1]2                                                             [21,5]2                                                      |
       0002          0004          0006                         0010            0012             0014                              0018             0020             0022                               0026           0028           0030          |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
1,2           3,4           5,6             7,8        9,10             11,12           13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31   |
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                                 0008                                                              0016                                                                0024                                            |
                                                 (0,0)                                                             (0,1)                                                               (0,5)   5                                       |
                                                 [9,0]2                                                            [14,1]2                                                             [21,5]2                                         |
       0002          0004          0006                         0010            0012             0014                              0018             0020             0022                               0026           0028            |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1) 24      |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1         |
1,2           3,4           5,6             7,8        9,10             11,12           13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28             29,30 |
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)          (24,5)|
                                                 0008                                                              0016                                                                0024                                            |
                                                 (0,0)                                                             (0,1)                                                               (0,5)   5                                       |
                                                 [9,0]2                                                            [14,1]2                                                             [21,5]2                                         |
       0002          0004          0006                         0010            0012             0014                              0018             0020             0022                               0026           0028            |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1) 24      |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1         |
1,2           3,4           5,6             7,8        9,10             11,12           13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28             29    |
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)          (24,5)|
                                                 0008                                                              0016                                                                0024                             |
                                                 (0,0)                                                             (0,1)                                                               (0,5)   5                        |
                                                 [9,0]2                                                            [14,1]2                                                             [21,5]2                          |
       0002          0004          0006                         0010            0012             0014                              0018             0020             0022                               0026            |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0) 16      |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1         |
1,2           3,4           5,6             7,8        9,10             11,12           13,14               15,16         17,18            19,20            21,22               23,24           25,26             27,28 |
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)          (16,5)|
                                                 0008                                                              0016                                                                0024                             |
                                                 (0,0)                                                             (0,1)                                                               (0,5)   5                        |
                                                 [9,0]2                                                            [14,1]2                                                             [21,5]2                          |
       0002          0004          0006                         0010            0012             0014                              0018             0020             0022                               0026            |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0) 16      |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1         |
1,2           3,4           5,6             7,8        9,10             11,12           13,14               15,16         17,18            19,20            21,22               23,24           25,26             27    |
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)          (16,5)|
                                                 0008                                                              0016                                                                0024              |
                                                 (0,0)                                                             (0,1)                                                               (0,5)   5         |
                                                 [9,0]2                                                            [14,1]2                                                             [21,5]2           |
       0002          0004          0006                         0010            0012             0014                              0018             0020             0022                                |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                 22      |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                             |
1,2           3,4           5,6             7,8        9,10             11,12           13,14               15,16         17,18            19,20            21,22               23,24              25,26 |
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)            (22,5)|
                                                 0008                                                              0016                                                                0024              |
                                                 (0,0)                                                             (0,1)                                                               (0,5)   5         |
                                                 [9,0]2                                                            [14,1]2                                                             [21,5]2           |
       0002          0004          0006                         0010            0012             0014                              0018             0020             0022                                |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                 22      |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                             |
1,2           3,4           5,6             7,8        9,10             11,12           13,14               15,16         17,18            19,20            21,22               23,24              25    |
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)            (22,5)|
                                                 0008                                                              0016                                                                   |
                                                 (0,0)                                                             (0,1)   21                                                             |
                                                 [9,0]2                                                            [14,1]2                                                                |
       0002          0004          0006                         0010            0012             0014                                 0018             0020             0022              |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                          (21,0,0)         (21,0,1)         (21,0,5) 18       |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                              [15,0]1          [11,1]1          [17,5]1           |
1,2           3,4           5,6             7,8        9,10             11,12           13,14               15,16            17,18            19,20            21,22               23,24  |
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)          (15,21,0)        (11,21,1)        (17,21,5)           (18,21)|
                                                 0008                                                              0016                                                                   |
                                                 (0,0)                                                             (0,1)   21                                                             |
                                                 [9,0]2                                                            [14,1]2                                                                |
       0002          0004          0006                         0010            0012             0014                                 0018             0020             0022              |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                          (21,0,0)         (21,0,1)         (21,0,5) 18       |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                              [15,0]1          [11,1]1          [17,5]1           |
1,2           3,4           5,6             7,8        9,10             11,12           13,14               15,16            17,18            19,20            21,22               23     |
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)          (15,21,0)        (11,21,1)        (17,21,5)           (18,21)|
                                                 0008                                                              0016                                                  |
                                                 (0,0)                                                             (0,1)   21                                            |
                                                 [9,0]2                                                            [14,1]2                                               |
       0002          0004          0006                         0010            0012             0014                                 0018             0020              |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                          (21,0,0)         (21,0,1) 17       |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                              [15,0]1          [11,1]1           |
1,2           3,4           5,6             7,8        9,10             11,12           13,14               15,16            17,18            19,20               21,22  |
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)          (15,21,0)        (11,21,1)           (17,21)|
                                                 0008                                                              0016                                                  |
                                                 (0,0)                                                             (0,1)   21                                            |
                                                 [9,0]2                                                            [14,1]2                                               |
       0002          0004          0006                         0010            0012             0014                                 0018             0020              |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                          (21,0,0)         (21,0,1) 17       |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                              [15,0]1          [11,1]1           |
1,2           3,4           5,6             7,8        9,10             11,12           13,14               15,16            17,18            19,20               21     |
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)          (15,21,0)        (11,21,1)           (17,21)|
                                                 0008                                                              0016                                 |
                                                 (0,0)                                                             (0,1)   21                           |
                                                 [9,0]2                                                            [14,1]2                              |
       0002          0004          0006                         0010            0012             0014                                 0018              |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                          (21,0,0) 11       |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                              [15,0]1           |
1,2           3,4           5,6             7,8        9,10             11,12           13,14               15,16            17,18               19,20  |
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)          (15,21,0)           (11,21)|
                                                 0008                                                              0016                                 |
                                                 (0,0)                                                             (0,1)   21                           |
                                                 [9,0]2                                                            [14,1]2                              |
       0002          0004          0006                         0010            0012             0014                                 0018              |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                          (21,0,0) 11       |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                              [15,0]1           |
1,2           3,4           5,6             7,8        9,10             11,12           13,14               15,16            17,18               19     |
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)          (15,21,0)           (11,21)|
                                                 0008                                                              0016                |
                                                 (0,0)                                                             (0,1)   21          |
                                                 [9,0]2                                                            [14,1]2             |
       0002          0004          0006                         0010            0012             0014                                  |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                  15       |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                               |
1,2           3,4           5,6             7,8        9,10             11,12           13,14               15,16               17,18  |
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)             (15,21)|
                                                 0008                                                              0016                |
                                                 (0,0)                                                             (0,1)   21          |
                                                 [9,0]2                                                            [14,1]2             |
       0002          0004          0006                         0010            0012             0014                                  |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                  15       |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                               |
1,2           3,4           5,6             7,8        9,10             11,12           13,14               15,16               17     |
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)             (15,21)|
                                                 0008                                                                 |
                                                 (0,0)  14                                                            |
                                                 [9,0]2                                                               |
       0002          0004          0006                            0010            0012             0014              |
       (9,0,0)       (9,0,1)       (9,0,5) 8                       (14,0,0)        (14,0,1)         (14,0,5) 13       |
       [3,0]1        [4,1]1        [7,5]1                          [10,0]1         [6,1]1           [12,5]1           |
1,2           3,4           5,6             7,8           9,10             11,12           13,14               15,16  |
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)         (10,14,0)        (6,14,1)        (12,14,5)           (13,14)|
                                                 0008                                                                 |
                                                 (0,0)  14                                                            |
                                                 [9,0]2                                                               |
       0002          0004          0006                            0010            0012             0014              |
       (9,0,0)       (9,0,1)       (9,0,5) 8                       (14,0,0)        (14,0,1)         (14,0,5) 13       |
       [3,0]1        [4,1]1        [7,5]1                          [10,0]1         [6,1]1           [12,5]1           |
1,2           3,4           5,6             7,8           9,10             11,12           13,14               15     |
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)         (10,14,0)        (6,14,1)        (12,14,5)           (13,14)|
                                                 0008                                                |
                                                 (0,0)  14                                           |
                                                 [9,0]2                                              |
       0002          0004          0006                            0010            0012              |
       (9,0,0)       (9,0,1)       (9,0,5) 8                       (14,0,0)        (14,0,1) 12       |
       [3,0]1        [4,1]1        [7,5]1                          [10,0]1         [6,1]1            |
1,2           3,4           5,6             7,8           9,10             11,12              13,14  |
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)         (10,14,0)        (6,14,1)           (12,14)|
                                                 0008                                                |
                                                 (0,0)  14                                           |
                                                 [9,0]2                                              |
       0002          0004          0006                            0010            0012              |
       (9,0,0)       (9,0,1)       (9,0,5) 8                       (14,0,0)        (14,0,1) 12       |
       [3,0]1        [4,1]1        [7,5]1                          [10,0]1         [6,1]1            |
1,2           3,4           5,6             7,8           9,10             11,12              13     |
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)         (10,14,0)        (6,14,1)           (12,14)|
                                                 0008                              |
                                                 (0,0)  14                         |
                                                 [9,0]2                            |
       0002          0004          0006                            0010            |
       (9,0,0)       (9,0,1)       (9,0,5) 8                       (14,0,0) 6      |
       [3,0]1        [4,1]1        [7,5]1                          [10,0]1         |
1,2           3,4           5,6             7,8           9,10               11,12 |
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)         (10,14,0)          (6,14)|
                                                 0008                              |
                                                 (0,0)  14                         |
                                                 [9,0]2                            |
       0002          0004          0006                            0010            |
       (9,0,0)       (9,0,1)       (9,0,5) 8                       (14,0,0) 6      |
       [3,0]1        [4,1]1        [7,5]1                          [10,0]1         |
1,2           3,4           5,6             7,8           9,10               11    |
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)         (10,14,0)          (6,14)|
                                                 0008               |
                                                 (0,0)  14          |
                                                 [9,0]2             |
       0002          0004          0006                             |
       (9,0,0)       (9,0,1)       (9,0,5) 8               10       |
       [3,0]1        [4,1]1        [7,5]1                           |
1,2           3,4           5,6             7,8              9,10   |
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)            (10,14)|
                                                 0008               |
                                                 (0,0)  14          |
                                                 [9,0]2             |
       0002          0004          0006                             |
       (9,0,0)       (9,0,1)       (9,0,5) 8               10       |
       [3,0]1        [4,1]1        [7,5]1                           |
1,2           3,4           5,6             7,8              9      |
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)            (10,14)|
       0002         0004         0006         |
       (0,0)        (0,1)        (0,5)  8     |
       [3,0]1       [4,1]1       [7,5]1       |
1,2          3,4          5,6            7,8  |
(3,0,0)      (4,0,1)      (7,0,5)        (8,0)|
       0002         0004         0006         |
       (0,0)        (0,1)        (0,5)  8     |
       [3,0]1       [4,1]1       [7,5]1       |
1,2          3,4          5,6            7    |
(3,0,0)      (4,0,1)      (7,0,5)        (8,0)|
       0002         0004         |
       (0,0)        (0,1)  7     |
       [3,0]1       [4,1]1       |
1,2          3,4            5,6  |
(3,0,0)      (4,0,1)        (7,0)|
       0002         0004         |
       (0,0)        (0,1)  7     |
       [3,0]1       [4,1]1       |
1,2          3,4            5    |
(3,0,0)      (4,0,1)        (7,0)|
       0002         |
       (0,0)  4     |
       [3,0]1       |
1,2            3,4  |
(3,0,0)        (4,0)|
       0002         |
       (0,0)  4     |
       [3,0]1       |
1,2            3    |
(3,0,0)        (4,0)|
1,2|
1|
""");
    else say(s);
   }

  static void test_csDeleteRandom()
   {sayCurrentTestName();
    final int    N = 32;
    final String F = "/tmp/memory/test_csDeleteDescending_local_" +N+"_";
    final String f = "/tmp/memory/test_csDeleteDescending_remote_"+N+"_";

    if (!fileExists(F+0))                                                                                               // Without this "if" the block gets executed in every server as well which is too much
     {new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).cs(false).immediate(true))
       {protected void treeCode()
         {new ForCount(One, new Int(N+1))
           {void body(Int Index)
             {insert(Index, Index.Mul(11));
             }
           };

          find(new Int(0)).valid().ok(false);                                                                           // Save trees
          dumpMainMemory(F, new Int("FileNo").set(0));
          new ForCount(One, new Int(N+1))
           {void body(Int Index)
             {delete(Index).i().ok(Index.Mul(11));
              dumpMainMemory(F, Index);
             }
           };
         }
       };
     }

    if (!onServer())                                                                                                    // Otherwise it will be printed on every server as well
     {new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).cs(!true).immediate(true).memoryFile(F+0))
       {protected void treeCode()
         {say("PPPP", printTree(), remoteExecutionMode(),  remoteExecutionArea());
         }
       };
     }


    if (true) new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).cs(true).immediate(false).memoryFile(F+0))
     {protected void treeCode()
       {dumpMainMemory(f, new Int("FileNo").set(0));

        final VerilogArrays.Array a = verilogArrays().new Array("loadRandomKeys", random_32);                           // Create an array of the random keys to be deleted so that the array is accessible from Verilog

        new ForCount(One, new Int("FileNo").set(N+1))
         {void body(Int Index)
           {final Int k = new Int("Key", Index);

            k.S();                                                                                                      // Load index of item we want
            new I()
             {void        a() {k.targetInt(random_32[Index.i()-1]); k.setValid();}
              String      v() {return intMemory().writeInt() + " <= "+a.dataRegisterName()+";";}                        // Translate index into key
              boolean trace() {return false;}
             };
            k.TW();                                                                                                     // Write key into variable
            delete(k).ok(k.Mul(11));
            count().ok(new Int("count").set(N).sub(Index));
            new I() {void a() {ok(countLocks(), 0); } boolean trace() {return false;}};

            dumpMainMemory(f, Index);
           }
         };
        maxSteps(9_999_999);
        execute();
        //say("AAAA", printTree());
       }
     };

    final StringBuilder s = new StringBuilder();
    for(int i = 0; i <= N; ++i)
     {new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).memoryFile(f+i))
       {protected void treeCode()
         {s.append(printTree());
          execute();
         }
       };
     }
    if (N == 32) ok(s, """
                                                 0008                                                              0016                                                                0024                                                         |
                                                 (0,0)                                                             (0,1)                                                               (0,5)   5                                                    |
                                                 [9,0]2                                                            [14,1]2                                                             [21,5]2                                                      |
       0002          0004          0006                         0010            0012             0014                              0018             0020             0022                               0026           0028           0030          |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
1,2           3,4           5,6             7,8        9,10             11,12           13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                                 0008                                                              0016                                                                0024                                                         |
                                                 (0,0)                                                             (0,1)                                                               (0,5)   5                                                    |
                                                 [9,0]2                                                            [14,1]2                                                             [21,5]2                                                      |
       0002          0004          0006                         0010            0011             0014                              0018             0020             0022                               0026           0028           0030          |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
1,2           3,4           5,6             7,8        9,10             11              13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                                 0008                                                              0016                                                                0024                                                         |
                                                 (0,0)                                                             (0,1)                                                               (0,5)   5                                                    |
                                                 [9,0]2                                                            [14,1]2                                                             [21,5]2                                                      |
       0002          0004          0006                         0010            0011             0014                              0018             0020             0022                               0026           0028           0030          |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
1,2           4             5,6             7,8        9,10             11              13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                                 0008                                                              0016                                                                0024                                                         |
                                                 (0,0)                                                             (0,1)                                                               (0,5)   5                                                    |
                                                 [9,0]2                                                            [14,1]2                                                             [21,5]2                                                      |
       0002          0004          0006                         0010            0011             0014                              0018             0020             0022                               0026           0028           0030          |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
1,2           4             5,6             7,8        9,10             11              13,14               15,16         17,18            19,20            21,22               23,24           25,26          28             29,30            31,32|
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                   0008                                                              0016                                                                0024                                                         |
                                   (0,0)                                                             (0,1)                                                               (0,5)   5                                                    |
                                   [9,0]2                                                            [14,1]2                                                             [21,5]2                                                      |
       0004          0006                         0010            0011             0014                              0018             0020             0022                               0026           0028           0030          |
       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
2,4           5,6             7,8        9,10             11              13,14               15,16         17,18            19,20            21,22               23,24           25,26          28             29,30            31,32|
(4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                   0008                                                              0016                                                                0024                                                         |
                                   (0,0)                                                             (0,1)                                                               (0,5)   5                                                    |
                                   [9,0]2                                                            [14,1]2                                                             [21,5]2                                                      |
       0004          0006                         0010            0011             0014                              0018             0020             0022                               0026           0028           0030          |
       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
2,4           5,6             7,8        9,10             11              13,14               15,16         17,18            19,20            21,22               24              25,26          28             29,30            31,32|
(4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                   0008                                                              0016                                                                0024                                                         |
                                   (0,0)                                                             (0,1)                                                               (0,5)   5                                                    |
                                   [9,0]2                                                            [14,1]2                                                             [21,5]2                                                      |
       0004          0006                         0010            0011             0014                              0018             0019             0022                               0026           0028           0030          |
       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
2,4           5,6             7,8        9,10             11              13,14               15,16         17,18            19               21,22               24              25,26          28             29,30            31,32|
(4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                   0007                                                              0016                                                                0024                                                         |
                                   (0,0)                                                             (0,1)                                                               (0,5)   5                                                    |
                                   [9,0]2                                                            [14,1]2                                                             [21,5]2                                                      |
       0004          0006                         0010            0011             0014                              0018             0019             0022                               0026           0028           0030          |
       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
2,4           5,6             7          9,10             11              13,14               15,16         17,18            19               21,22               24              25,26          28             29,30            31,32|
(4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                   0007                                                              0016                                               0024                                                         |
                                   (0,0)                                                             (0,1)                                              (0,5)   5                                                    |
                                   [9,0]2                                                            [14,1]2                                            [21,5]2                                                      |
       0004          0006                         0010            0011             0014                              0019             0022                               0026           0028           0030          |
       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
2,4           5,6             7          9,10             11              13,14               15,16         17,19            21,22               24              25,26          28             29,30            31,32|
(4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                   0007                                                              0016                                               0024                                                         |
                                   (0,0)                                                             (0,1)                                              (0,5)   5                                                    |
                                   [9,0]2                                                            [14,1]2                                            [21,5]2                                                      |
       0004          0006                         0010            0011             0014                              0019             0022                               0026           0028           0030          |
       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
4             5,6             7          9,10             11              13,14               15,16         17,19            21,22               24              25,26          28             29,30            31,32|
(4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                   0007                                                              0016                                               0024                                                         |
                                   (0,0)                                                             (0,1)                                              (0,5)   5                                                    |
                                   [9,0]2                                                            [14,1]2                                            [21,5]2                                                      |
       0004          0006                         0010            0011             0014                              0019             0022                               0026           0028           0030          |
       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
4             5,6             7          9,10             11              13,14               15,16         17,19            21,22               24              25,26          28             29,30            32   |
(4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
                                   0007                                                              0016                                               0024                                          |
                                   (0,0)                                                             (0,1)                                              (0,5)   5                                     |
                                   [9,0]2                                                            [14,1]2                                            [21,5]2                                       |
       0004          0006                         0010            0011             0014                              0019             0022                               0028           0030          |
       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,1)         (21,0,5) 18                        (5,0,1)        (5,0,5) 2     |
       [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [11,1]1          [17,5]1                            [16,1]1        [24,5]1       |
4             5,6             7          9,10             11              13,14               15,16         17,19            21,22               24              26,28          29,30            32   |
(4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (11,21,1)        (17,21,5)           (18,21)         (16,5,1)       (24,5,5)         (2,5)|
                                   0007                                                              0015                                               0024                                          |
                                   (0,0)                                                             (0,1)                                              (0,5)   5                                     |
                                   [9,0]2                                                            [14,1]2                                            [21,5]2                                       |
       0004          0006                         0010            0011             0014                              0019             0022                               0028           0030          |
       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,1)         (21,0,5) 18                        (5,0,1)        (5,0,5) 2     |
       [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [11,1]1          [17,5]1                            [16,1]1        [24,5]1       |
4             5,6             7          9,10             11              13,14               15            17,19            21,22               24              26,28          29,30            32   |
(4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (11,21,1)        (17,21,5)           (18,21)         (16,5,1)       (24,5,5)         (2,5)|
                                   0007                                              0015                                               0024                                          |
                                   (0,0)                                             (0,1)                                              (0,5)   5                                     |
                                   [9,0]2                                            [14,1]2                                            [21,5]2                                       |
       0004          0006                         0010             0014                              0019             0022                               0028           0030          |
       (9,0,1)       (9,0,5) 8                    (14,0,0)         (14,0,5) 13                       (21,0,1)         (21,0,5) 18                        (5,0,1)        (5,0,5) 2     |
       [4,1]1        [7,5]1                       [10,0]1          [12,5]1                           [11,1]1          [17,5]1                            [16,1]1        [24,5]1       |
4             5,6             7          9,10             11,14               15            17,19            21,22               24              26,28          29,30            32   |
(4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (12,14,5)           (13,14)       (11,21,1)        (17,21,5)           (18,21)         (16,5,1)       (24,5,5)         (2,5)|
                                   0007                                              0015                                               0024                             |
                                   (0,0)                                             (0,1)                                              (0,5)   5                        |
                                   [9,0]2                                            [14,1]2                                            [21,5]2                          |
       0004          0006                         0010             0014                              0019             0022                               0028            |
       (9,0,1)       (9,0,5) 8                    (14,0,0)         (14,0,5) 13                       (21,0,1)         (21,0,5) 18                        (5,0,1) 24      |
       [4,1]1        [7,5]1                       [10,0]1          [12,5]1                           [11,1]1          [17,5]1                            [16,1]1         |
4             5,6             7          9,10             11,14               15            17,19            21,22               24              26,28             29,30 |
(4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (12,14,5)           (13,14)       (11,21,1)        (17,21,5)           (18,21)         (16,5,1)          (24,5)|
                                   0007                             0015                                               0024                             |
                                   (0,0)                            (0,1)                                              (0,5)   5                        |
                                   [9,0]2                           [14,1]2                                            [21,5]2                          |
       0004          0006                         0010                              0019             0022                               0028            |
       (9,0,1)       (9,0,5) 8                    (14,0,0) 13                       (21,0,1)         (21,0,5) 18                        (5,0,1) 24      |
       [4,1]1        [7,5]1                       [10,0]1                           [11,1]1          [17,5]1                            [16,1]1         |
4             5,6             7          9,10                14,15         17,19            21,22               24              26,28             29,30 |
(4,9,1)       (7,9,5)         (8,9)      (10,14,0)           (13,14)       (11,21,1)        (17,21,5)           (18,21)         (16,5,1)          (24,5)|
                                   0007                                                               0024                             |
                                   (0,0)                                                              (0,5)   5                        |
                                   [9,0]2                                                             [21,5]2                          |
       0004          0006                         0010             0015             0019                               0028            |
       (9,0,1)       (9,0,5) 8                    (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,1) 24      |
       [4,1]1        [7,5]1                       [10,0]1          [13,1]1          [11,5]1                            [16,1]1         |
4             5,6             7          9,10             14,15            17,19               22,24           26,28             29,30 |
(4,9,1)       (7,9,5)         (8,9)      (10,21,0)        (13,21,1)        (11,21,5)           (18,21)         (16,5,1)          (24,5)|
                     0007                                                               0024                             |
                     (0,0)                                                              (0,5)   5                        |
                     [9,0]2                                                             [21,5]2                          |
       0006                         0010             0015             0019                               0028            |
       (9,0,5) 8                    (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,1) 24      |
       [7,5]1                       [10,0]1          [13,1]1          [11,5]1                            [16,1]1         |
4,6             7          9,10             14,15            17,19               22,24           26,28             29,30 |
(7,9,5)         (8,9)      (10,21,0)        (13,21,1)        (11,21,5)           (18,21)         (16,5,1)          (24,5)|
                     0007                                                               0022                             |
                     (0,0)                                                              (0,5)   5                        |
                     [9,0]2                                                             [21,5]2                          |
       0006                         0010             0015             0019                               0028            |
       (9,0,5) 8                    (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,1) 24      |
       [7,5]1                       [10,0]1          [13,1]1          [11,5]1                            [16,1]1         |
4,6             7          9,10             14,15            17,19               22              26,28             29,30 |
(7,9,5)         (8,9)      (10,21,0)        (13,21,1)        (11,21,5)           (18,21)         (16,5,1)          (24,5)|
       0007                                                               0022                             |
       (0,0)                                                              (0,5)   5                        |
       [9,0]2                                                             [21,5]2                          |
                      0010             0015             0019                               0028            |
 8                    (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,1) 24      |
                      [10,0]1          [13,1]1          [11,5]1                            [16,1]1         |
  6,7        9,10             14,15            17,19               22              26,28             29,30 |
  (8,9)      (10,21,0)        (13,21,1)        (11,21,5)           (18,21)         (16,5,1)          (24,5)|
       0007                                                               0022                             |
       (0,0)                                                              (0,5)   5                        |
       [9,0]2                                                             [21,5]2                          |
                      0009             0015             0019                               0028            |
 8                    (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,1) 24      |
                      [10,0]1          [13,1]1          [11,5]1                            [16,1]1         |
  6,7        9                14,15            17,19               22              26,28             29,30 |
  (8,9)      (10,21,0)        (13,21,1)        (11,21,5)           (18,21)         (16,5,1)          (24,5)|
       0007                                                               0022                             |
       (0,0)                                                              (0,5)   5                        |
       [9,0]2                                                             [21,5]2                          |
                      0009             0015             0019                               0028            |
 8                    (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,1) 24      |
                      [10,0]1          [13,1]1          [11,5]1                            [16,1]1         |
  6,7        9                14,15            17,19               22              28                29,30 |
  (8,9)      (10,21,0)        (13,21,1)        (11,21,5)           (18,21)         (16,5,1)          (24,5)|
       0007                                                               0022              |
       (0,0)                                                              (0,5)   5         |
       [9,0]2                                                             [21,5]2           |
                      0009             0015             0019                                |
 8                    (21,0,0)         (21,0,1)         (21,0,5) 18                 24      |
                      [10,0]1          [13,1]1          [11,5]1                             |
  6,7        9                14,15            17,19               22                 28,29 |
  (8,9)      (10,21,0)        (13,21,1)        (11,21,5)           (18,21)            (24,5)|
                                                            0022              |
                                                            (0,5)   5         |
                                                            [21,5]2           |
        0007             0015             0019                                |
        (21,0,0)         (21,0,4)         (21,0,5) 18                 24      |
        [8,0]1           [13,4]1          [11,5]1                             |
6,7             14,15            17,19               22                 28,29 |
(8,21,0)        (13,21,4)        (11,21,5)           (18,21)            (24,5)|
                                                            0022              |
                                                            (0,5)   5         |
                                                            [21,5]2           |
        0007             0015             0019                                |
        (21,0,0)         (21,0,4)         (21,0,5) 18                 24      |
        [8,0]1           [13,4]1          [11,5]1                             |
7               14,15            17,19               22                 28,29 |
(8,21,0)        (13,21,4)        (11,21,5)           (18,21)            (24,5)|
                                                            0022              |
                                                            (0,5)   5         |
                                                            [21,5]2           |
        0007             0015             0019                                |
        (21,0,0)         (21,0,4)         (21,0,5) 18                 24      |
        [8,0]1           [13,4]1          [11,5]1                             |
7               14,15            17,19               22                 28    |
(8,21,0)        (13,21,4)        (11,21,5)           (18,21)            (24,5)|
       0007          0015           0022            |
       (0,0)         (0,1)          (0,2)   24      |
       [8,0]1        [13,1]1        [18,2]1         |
7            14,15          19,22             28    |
(8,0,0)      (13,0,1)       (18,0,2)          (24,0)|
       0007          0015            |
       (0,0)         (0,1)   18      |
       [8,0]1        [13,1]1         |
7            14,15             19,22 |
(8,0,0)      (13,0,1)          (18,0)|
        0014            |
        (0,1)   18      |
        [13,1]1         |
7,14              19,22 |
(13,0,1)          (18,0)|
        0007            |
        (0,1)   18      |
        [13,1]1         |
7                 19,22 |
(13,0,1)          (18,0)|
7,22|
22|
""");
    else say(s);
   }

  static void test_saveReload(boolean Ex)
   {sayCurrentTestName();
    for (int i : range(1, 6))
     {final int           N = powerTwo(i);
      final String saveFile = "/tmp/memory/test_saveReload"+N+"_"+(Ex ? 1 : 0);                                         // File name reflects test configuration to make sure that a tree is written out in delayed mode

      if (!fileExists(saveFile))                                                                                        // Create a tree and save it to a file
       {final Tree t = new Tree(new Build().maxLeafSize(2).maxBranchSize(3).numberOfNodes(N).immediate(Ex))
         {protected void treeCode()
           {new ForCount(One, new Int(N+1))
             {void body(Int Index)
               {insert(Index, Index.Mul(11));
                freeAllLocks();
               }
             };
            saveTree(saveFile);
            maxSteps(9_999_999);
            execute();
           }
         };
       }

      final Tree t = loadTree(saveFile);
      if (N == 2) ok(t.printTree(), """
1,2|
""");
      else if (N == 4) ok(t.printTree(), """
       0002         |
       (0,4)  2     |
       [3,4]1       |
1,2            3,4  |
(3,0,4)        (2,0)|
""");
      else if (N == 8) ok(t.printTree(), """
       0002         0004         0006         |
       (0,0)        (0,1)        (0,5)  2     |
       [3,0]1       [4,1]1       [7,5]1       |
1,2          3,4          5,6            7,8  |
(3,0,0)      (4,0,1)      (7,0,5)        (2,0)|
""");
      else if (N == 16) ok(t.printTree(), """
                                                 0008                                                       |
                                                 (0,2)  5                                                   |
                                                 [9,2]2                                                     |
       0002          0004          0006                          0010          0012           0014          |
       (9,0,0)       (9,0,1)       (9,0,5) 8                     (5,0,0)       (5,0,1)        (5,0,5) 2     |
       [3,0]1        [4,1]1        [7,5]1                        [10,0]1       [6,1]1         [12,5]1       |
1,2           3,4           5,6             7,8          9,10           11,12         13,14            15,16|
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)        (10,5,0)       (6,5,1)       (12,5,5)         (2,5)|
""");
      else if (N == 32) ok(t.printTree(), """
                                                 0008                                                              0016                                                                0024                                                         |
                                                 (0,0)                                                             (0,1)                                                               (0,5)   5                                                    |
                                                 [9,0]2                                                            [14,1]2                                                             [21,5]2                                                      |
       0002          0004          0006                         0010            0012             0014                              0018             0020             0022                               0026           0028           0030          |
       (9,0,0)       (9,0,1)       (9,0,5) 8                    (14,0,0)        (14,0,1)         (14,0,5) 13                       (21,0,0)         (21,0,1)         (21,0,5) 18                        (5,0,0)        (5,0,1)        (5,0,5) 2     |
       [3,0]1        [4,1]1        [7,5]1                       [10,0]1         [6,1]1           [12,5]1                           [15,0]1          [11,1]1          [17,5]1                            [22,0]1        [16,1]1        [24,5]1       |
1,2           3,4           5,6             7,8        9,10             11,12           13,14               15,16         17,18            19,20            21,22               23,24           25,26          27,28          29,30            31,32|
(3,9,0)       (4,9,1)       (7,9,5)         (8,9)      (10,14,0)        (6,14,1)        (12,14,5)           (13,14)       (15,21,0)        (11,21,1)        (17,21,5)           (18,21)         (22,5,0)       (16,5,1)       (24,5,5)         (2,5)|
""");
      else stop(t.printTree());
     }
   }

  static void test_saveReload()
   {          test_saveReload(true);
              test_saveReload(false);
   }

  static void test_keyPrefix(boolean Ex)
   {sayCurrentTestName();
    final String saveFile = "/tmp/memory/test_keyPrefix_"+(Ex ? 1 : 0);
    deleteFile(saveFile);
    final Tree t = new Tree(new Build().maxLeafSize(8).maxBranchSize(5).keyMaxSize(4).numberOfNodes(9).immediate(Ex))
     {protected void treeCode()
       {ok(keyMaxSize, 4);
        ok(build.leaf  .keyMaxSize, 4);
        ok(build.branch.keyMaxSize, 4);
        saveTree(saveFile);
        maxSteps(9_999_999);
        execute();
       }
     };
    final Tree u = loadTree(saveFile);
    ok(u.keyMaxSize, 4);
    ok(u.dumpTree().toString().contains("KeyMaxSize    :    4"), true);
   }

  static void test_keyPrefix()
   {          test_keyPrefix(true);
              test_keyPrefix(false);
   }

  static void oldTests()                                                                                                // Tests thought to be in good shape
   {if (runTest( 1)) test_tree();
    if (runTest( 2)) test_insertAscending();
    if (runTest( 3)) test_insertMerged();
    if (runTest( 4)) test_insertReverse();
    if (runTest( 5)) test_insertRandom32();
    if (runTest( 6)) test_deleteAscending();                                                                            // 68090 integers, 2374 fast integers, 24307 bits: with both For and ForCount in bitset with fast integer indexes.  Openroad takes hours with  fast integers. Die larger than 2000*2000?  Restricted fast integers to first 4 for loops in bitset:  68090 integers, 1366 fast integers, 24307 bits.
    if (runTest( 7)) test_deleteDescending();
    if (runTest( 8)) test_deleteRandom32();
    if (runTest( 9)) test_update();
    if (runTest(10)) test_find();
    if (runTest(11)) test_traverse();
    if (runTest(12)) test_csFind();
    if (runTest(13)) test_csInsertAscending();                                                                          // 993,232 / 932,958 / 872,638 / 799,838 / 778,544 / 757,250 / 742,013 / 726,776 / 699,182 / 665,924 / 654,831 / 654,193
    if (runTest(14)) test_csInsertDescending();
    if (runTest(15)) test_csInsertRandom();
    if (runTest(16)) test_csDeleteAscending();
    if (runTest(17)) test_csDeleteDescending();
    if (runTest(18)) test_csDeleteRandom();
    if (runTest(19)) test_saveReload();
    if (runTest(20)) test_keyPrefix();
    if (runTest(21)) {}
    if (runTest(22)) {}
    if (runTest(23)) {}
    if (runTest(24)) {}
    if (runTest(25)) {}
    if (runTest(26)) {}
    if (runTest(27)) {}
    if (runTest(28)) {}
    if (runTest(29)) {}
    if (runTest(20)) {}
    if (runTest(31)) {}
    if (runTest(32)) {}
   }

  static void newTests()                                                                                                // Tests being worked on
   {//oldTests();
    //test_csInsertAscending();
    //test_insertAscending();
    test_saveReload();
   }

  public static void main(String[] args)                                                                                // Test if called as a program
   {mainArguments = args;                                                                                               // Test groups if supplied
    try                                                                                                                 // Get a traceback in a format clickable in Geany if something goes wrong to speed up debugging.
     {deleteAllFilesInVerilogTestsFolder();                                                                             // Delete generated Verilog files created by a prior run of the current test
      if (github_action) oldTests(); else newTests();                                                                   // Tests to run
      if (coverageAnalysis && github_action) coverageAnalysis(12);                                                      // Coverage analysis
      //say(subPrint());
      printExecutionCoverageGlobal(4);                                                                                  // Find locations in the java code that generated instructions that were never tested
      testSummary();                                                                                                    // Summarize test results
      executionStatistics();                                                                                            // Program execution statistics
      System.exit(testsFailed);
     }
    catch(Exception e)                                                                                                  // Get a traceback in a format clickable in Geany
     {say(e);
      say(fullTraceBack(e));
      System.exit(1);
     }
   }
 }

// perl -M"MakeWithPerl" -e"MakeWithPerl::makeWithPerl" -I/home/phil/perl/cpan/MakeWithPerl/lib -- --run "/home/phil/btreeList/Tree.java" --javaHome "/home/phil/btreeList" (in directory: /home/phil/btreeList)
