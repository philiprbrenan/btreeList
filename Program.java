//----------------------------------------------------------------------------------------------------------------------
// Create a micro-coded cpu in synthesizable Verilog from a Java program coded using just ints, bits, bints and memory
// Philip R Brenan at appaapps dot com, Appa Apps Ltd Inc., 2026
//----------------------------------------------------------------------------------------------------------------------
// Log changes to memory so that the changes can be undone
// Add current transaction field to the end of memory after height so that each memory area can record the transaction currently being used to process it and thus make the memory area wait for a transaction to finish before another transaction can start processing the same block of memory
// Reduce memory used by InstructionMatches
// How many variables are actually used on the servers versus the client?
// Create a pc(int target) to set the pc and change all program().pc = statements to use it
// Remove check, Check and replace with TestResult
package com.AppaApps.Silicon;                                                                                           // Btree in a block on the surface of a silicon chip.

import java.util.*;
import java.util.function.*;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.nio.channels.*;

//D1 Construct                                                                                                          // Generate the Btree algorithm in Verilog from the equivalent Java code to produce the kernel of "Database on a Chip"

public class Program extends Test                                                                                       // Develop and test a Java program to create a micro-coded cpu in Verilog
 {final static String                     currentProject = "Long keys";                                                 // Perform redistribution of left and right inside a for loop to reduce the number of instructions generated
  final static boolean        suppressInstructionTracing = true;                                                        // Write a trace record for each instruction - the dump of program state at the end of the run will be the test of whether the program ran as expected
  final static boolean        suppressLocateInstructions = true;                                                        // Do not add traceback comments to instructions to help locate the point in the Java code at which the Verilog was generated - requires a lot of memory. Required for coverage analysis
  final static boolean                suppressLocateVars = github_action;                                               // Do not add traceback comments to variables to locate their point of definition
  final static boolean              compressInstructions = true;                                                        // Compress out identical instructions. Doing so makes Yosys run a lot faster.
  final static boolean                   generateVerilog =!true;                                                        // Generate Verilog version of each program
  final static boolean                        runVerilog = true;                                                        // Execute  Verilog version of each program
  final static boolean                runSiliconCompiler = true;                                                        // Run silicon compiler on github or print docker command to run it locally when running locally as it takes a long time and so needs to be run from the command line rather than tying up geany for a long time
  final static boolean                          runYosys =!true;                                                        // Run synthesis via Yosys to provide a fast check as to whether the Verilog code is synthesizable
//final static boolean                        runOpenRAM = true;                                                        // Run OpenRAM to create memories for programs
  final static boolean         compressInstructionLabels = true;                                                        // Reduce the instruction loop case statement by using an array to find the first instruction in the equivalence class associated with each instruction and recording that single instruction id as the sole label for each case statement possibilities
  final static boolean    suppressIntegerUsageStatistics = true;                                                        // Print read/write usage of integers
  final static boolean       suppressInstructionCoverage = true;                                                        // Track instruction execution by location in Java code where the instruction was generated
  final static boolean       suppressExecutionStatistics = true;                                                        // Print wasted read and write operations and other execution statistics
  final static boolean             suppressResetOnUnpack = true;                                                        // Suppress the reset of all the non constant variables on a server before an unpack to prevent server variables persisting across remote execution calls
  final static boolean           suppressAreaToVarChecks =!true;                                                        // Suppress area to variable checking which ensures that an area remains locked long enough to allow the client to make use of the data obtained from a server without the possibility of another process modifying that data while the original process is still relying on it
  final boolean                               checkLocks = true;                                                        // Check that memory has been locked before accessing it.  Implied by client server mode.
  final static int                        verilogTimeOut = 4000;                                                        // Time out a Icarus Verilog run after this many seconds if running locally
  final int                deltaInstructionTraceLocation = 2000;                                                        // Definition of near for instructions
  final int                     instructionTraceLocation = 118185;                                                      // Trace instructions near this instruction regardless of the setting of "suppressInstructionTracing"

  final static FileNames                   verilogFolder = new FileNames().verilog();                                   // Verilog folder contains temporary files which hold the generated Verilog and related files
  final static FileNames              verilogTestsFolder = verilogFolder.tests();                                       // Verilog tests
  final FileNames                      verilogTestFolder = verilogTestsFolder.down(testName()).file(testName());        // Verilog test
  final FileNames              verilogTestIncludesFolder = verilogTestFolder.includes();                                // Verilog test includes folder containing the include files needed for running Verilog tests
  final FileNames                       verilogLogFolder = verilogFolder.logs();                                        // Verilog log folder
  final FileNames                         blackBoxFolder = verilogTestFolder.blackBoxes();                              // Verilog black boxes
  final FileNames                             traceFiles = verilogTestFolder.traceFile();                               // Verilog trace file
  final static String          siliconCompilerImageLocal = "ghcr.io/philiprbrenan/sc_local:latest";                     // Docker container containing silicon compiler when running locally
  final static String         siliconCompilerImageGitHub = "ghcr.io/philiprbrenan/sc_github:latest";                    // Docker container containing silicon compiler when running on github
  final static int                            padVerilog = 32;                                                          // Padding for components of the generated Verilog code

  final Program                            parentProgram;                                                               // Redirect the code and variables of one program to the specified parent to allow components that have been tested in isolation to be integrated into the larger parent program.
  final Stack<I>                                    code;                                                               // Machine code instructions
  final Stack<Label>                              labels;                                                               // Labels for instructions in this process
  final Stack<FileNames>                      blackBoxes;                                                               // Black box files created
  final Memory                                mainMemory;                                                               // Optional memory associated with the program
  final        Stack<Memory>                    memories;                                                               // Memories used by this program and its dependent programs
  final        Stack<Int>                           ints;                                                               // Int variables. These are addressed individually by Java and Verilog and expanded into named registers by Yosys.
  final        Stack<Bit>                           bits;                                                               // Bit variables processed in the same way as ints.
  final static Stack<String>                        subs = new Stack<>();                                               // Name of the current method is cached here so that we can count instructions
  final static TreeMap<String,Counter> instructionCounts = new TreeMap<>();                                             // Count instructions by subroutine in which they are added
  final static TreeMap<String,Counter>  instructionCover = new TreeMap<>();                                             // Instruction coverage over all tests showing which parts of the java code has generated instructions which have and have not been executed
  final static Counts                        wastedReads = new Counts();                                                // Locations which pointlessly reread the same value from memory
  final static Counts                       wastedWrites = new Counts();                                                // Locations which pointlessly rewrote the same value into memory
  final DumpLocations                      dumpLocations;                                                               // Locations in the code at which dumps have been requested
  final VerilogArrays                      verilogArrays;                                                               // Verilog read only array definitions that are mapped into a read only memory to prevent Yosys from expanding them.
  final TreeMap<Integer,Integer>              pcConstant;                                                               // Instruction equivalence set identified by program counter
  final Memory                                 intMemory;                                                               // Integer memory - the Java phases use their own storage for integers and booleans but do rely on the memory control registers
  final Memory                                 bitMemory;                                                               // Boolean memory - the Java phases use their own storage for integers and booleans but do rely on the memory control registers
  final String                                     cawci = "arrayData_pcConstant";                                      // The name of the variable containing the constant associated with the current instruction
  static String                                subsTrace = null;                                                        // Traceback through the methods currently active
  final Int                                         Zero;                                                               // Integer constant zero
  final Int                                          One;                                                               // Integer constant one
  final String                               programName;                                                               // Name of program to assist in debugging multi program executions
  final Build                                      build;                                                               // Build parameter list used to construct the program
  final UnixDomainServer []            unixDomainServers;                                                               // Array of servers
  final int                              numberOfServers;                                                               // Number of servers
  final int                    remoteExecutionBufferSize = 1 << 12;                                                     // Buffer size for transferring data to and from the servers
  int                             initializationCodeSize = 0;                                                           // The upper limit of the initialization code
  final String                                memoryFile;                                                               // Load memory from this file if specified
  I                                            executing = null;                                                        // Instruction currently being executed
  I                                            compiling = null;                                                        // Instruction currently being compiled
  int                                      transactionId;                                                               // Transaction Id - this is used to identify the holders of a lock
  int                                           maxSteps = 9_999_999;                                                   // Number of steps permitted in code execution - this provides some protection against endless loops during development
  int                                              steps = 0;                                                           // Number of instruction steps executed so far during the latest execution of this program
  int                                                 pc;                                                               // Program counter indicating the instruction to be executed after the current one
  int                                          currentPc = 0;                                                           // Current program counter
  int                                             jtrace = 0;                                                           // Count the number of  times jtrace() has been called to demonstrate that each instruction generates one matching call to jtrace
  int                                             vtrace = 0;                                                           // Count the number of  times vtrace() has been called to demonstrate that each instruction generates one matching call to vtrace
  int                                          nextIntId = 0;                                                           // Unique id for each Int held in memory
  int                                      nextFastIntId = 0;                                                           // Unique id for each Int held in registers to make access faster
  int                                          nextBitId = 0;                                                           // Unique id for each Bit
  int                                         scDieAreaX = 1_000;                                                       // Default size of x dimension for chip. Was 1000x1000 before fast integers for "forCount" made this too small for tree delete
  int                                         scDieAreaY = 1_000;                                                       // Default size of y dimension for chip
  boolean                                      immediate = false;                                                       // Execute immediately if true else generate machine code and execute later
  boolean                        initializedForExecution = false;                                                       // Whether the program has been initialized for execution or not
  boolean                              generatingVerilog = false;                                                       // Whether or not we are generating Verilog at the moment
  RemoteExecution                      inRemoteExecution = null;                                                        // Remote execution block currently being executed
  final RemoteExecution.Modes        remoteExecutionMode;                                                               // Normally run in local mode, but client and server modes are also possible
  final Integer                      remoteExecutionArea;                                                               // The area of memory controlled by this program if it is running in server mode
  final TreeMap<Integer,TreeSet<Computable>>   areaToVar = new TreeMap<>();                                             // The area of memory (one or more) that gave rise to the result in this variable
  final boolean                         clientServerMode;                                                               // Running in client server mode if set else local mode
  ByteBuffer                   currentServerInputMessage;                                                               // Current input message being processed when operating in server mode
  ByteBuffer                   currentServerExputMessage;                                                               // Current output message being created when operating in server mode

  static class Build                                                                                                    // Builder for this program
   {boolean                     immediate = false;                                                                      // Immediate mode
    Program                 parentProgram = null;                                                                       // Parent program
    Integer                          size = null;                                                                       // Size of memory used by this program
    AddressToArea           addressToArea = addressToZero();                                                            // Address to area mapping
    String                           name = null;                                                                       // Name of the program for debugging purposes - a program is not required to have a name
    int                   numberOfServers = 0;                                                                          // Number of servers used by this program
    String                     memoryFile;                                                                              // Memory file

    Build immediate ()                                      {immediate     = true;                         return this;}
    Build immediate (boolean Immediate)                     {immediate     = Immediate;                    return this;}
    Build    parent (Program    Parent)                     {parentProgram = Parent;                       return this;}
    Build      name (String       Name)                     {name          = Name;                         return this;}
    Build    memory (int Size)                              {size = Size; addressToArea = addressToZero(); return this;}
    Build    memory (int Size, AddressToArea AddressToArea) {size = Size; addressToArea = AddressToArea;   return this;}
    Build      load (String MemoryFile)                     {memoryFile    = MemoryFile;                   return this;}
    Build        cs (int NumberOfServers)                   {numberOfServers = NumberOfServers;            return this;}
   }  // Build

  Program (Build Build)                                                                                                 // Construct
   {build           = Build;
    immediate       = Build.immediate;                                                                                  // Immediate or delayed execution. If after lock testing is in progress immediate mode is required
    parentProgram   = Build.parentProgram == null ? this : Build.parentProgram;                                         // Parent program that will contain the code
    programName     = Build.name;                                                                                       // Program name
    makePath(verilogTestFolder.folder);                                                                                 // Verilog folder for this test
    memoryFile      = Build.memoryFile;                                                                                 // Memory file
    final boolean p = program() == this;                                                                                // Whether we are in the executable program
    code            = p ? new Stack<>()       : program().code;                                                         // Machine code instructions
    labels          = p ? new Stack<>()       : program().labels;                                                       // Labels for instructions in this process
    blackBoxes      = p ? new Stack<>()       : program().blackBoxes;                                                   // Black box files created
    memories        = p ? new Stack<>()       : program().memories;                                                     // Memories used by this program and its dependent programs
    ints            = p ? new Stack<>()       : program().ints;                                                         // Int variables. These are addressed individually by Java and Verilog and expanded into named registers by Yosys.
    bits            = p ? new Stack<>()       : program().bits;                                                         // Bit variables processed in the same way as ints.
    dumpLocations   = p ? new DumpLocations() : program().dumpLocations;                                                // Locations in the code at which dumps have been requested
    verilogArrays   = p ? new VerilogArrays() : program().verilogArrays;                                                // Verilog read only array definitions that are mapped to Read Only Memory to prevent Yosys from expanding them.
    pcConstant      = p ? new TreeMap<>()     : program().pcConstant;                                                   // Instruction equivalence set identified by program counter
    intMemory       = p ? new Memory(0, "Ints", new Memory.ReadWrite(), null, null) : program().intMemory;              // Integer memory - the Java phases use their own storage for integers and booleans but do rely on the memory control registers
    bitMemory       = p ? new Memory(0, "Bits", new Memory.ReadWrite(), null, null) : program().bitMemory;              // Boolean memory - the Java phases use their own storage for integers and booleans but do rely on the memory control registers
    Zero            = p ? new Int(0) : program().Zero;                                                                  // Integer constant zero
    One             = p ? new Int(1) : program().One;                                                                   // Integer constant one

    final boolean s =     Build.size != null;                                                                           // An amount of memory was requested
    final int     S = s ? Build.size : 0;                                                                               // Amount of memory required

    mainMemory      = p || s ? new Memory(S, "program", new Memory.ReadWrite(), build.addressToArea, memoryFile) :      // Main memory associated with either the main program or a sub program using an independent memory
                      program().mainMemory;                                                                             // Sub program uses main program memory

    final String av = mainArg(UnixDomainServer.areaKeyWord), sv = mainArg(UnixDomainServer.serverKeyWord);              // Command line keywords that supply information about this server
    if      (sv                    != null) remoteExecutionMode = RemoteExecution.Modes.Server;                         // Set execution mode to Server
    else if (Build.numberOfServers != 0   ) remoteExecutionMode = RemoteExecution.Modes.Client;                         // Set execution mode to client
    else                                    remoteExecutionMode = RemoteExecution.Modes.Local;                          // Set execution mode to Local by default

    remoteExecutionArea = av == null ? null : Integer.valueOf(av);                                                      // Memory area controlled by server if any
    numberOfServers     = sv != null ? 1 : Build.numberOfServers;                                                       // Number of servers if running in client server mode
    unixDomainServers   = new UnixDomainServer[numberOfServers];                                                        // Local execution as opposed to client / server execution. On the server there is only one server, but the client has access to all the servers.
    clientServerMode    = remoteExecutionMode != RemoteExecution.Modes.Local;                                           // Local execution as opposed to client / server execution. On the server there is only one server, but the client has access to all the servers.
    if (Build.parentProgram == null && clientServerMode)
     {if (build.addressToArea == null) stop("Address to area required in client server mode");
     }
    initializationCodeSize = codeSize();                                                                                // The upper limit of the initialization code
    code();                                                                                                             // Load or execute the code associated with this program
   }

  protected void     code () {}                                                                                         // Override to provide some code for this program
  Program         program () {return parentProgram;}                                                                    // Address this program
  boolean       immediate () {return program().immediate;}                                                              // Executing immediately via interpretation
  boolean     isExecuting () {return program().executing != null;}                                                      // Executing machine code
  void     executingCheck () {if (!isExecuting()) stop("Not executing");}                                               // Confirm that code is being executed and that consequently an instruction should be executed otherwise complain
  void parentProgramCheck () {if (program() != program().program()) stop("Parent program not set to parent program");}  // Check that code is being written to the expected program
  Memory.Locks      locks () {return program().mainMemory.locks;}                                                       // Locks on the main memory used by the program
  int       transactionId () {return program().transactionId;}                                                          // Number of transaction being executed by this program
  void      transactionId (int TransactionId) {program().transactionId = TransactionId;}                                // Set the transaction id
  boolean                  clientServerMode () {return program().clientServerMode;}                                     // Client server mode of main program
  RemoteExecution         inRemoteExecution () {return program().inRemoteExecution;}                                    // Already in remote execution if set
  Integer               remoteExecutionArea () {return program().remoteExecutionArea;}                                  // Remote execution area of main program
  RemoteExecution.Modes remoteExecutionMode () {return program().remoteExecutionMode;}                                  // Remote execution mode of main program
  UnixDomainServer []     unixDomainServers () {return program().unixDomainServers;}                                    // Array of servers
  int                       numberOfServers () {return program().numberOfServers;}                                      // Number of servers
  ByteBuffer      currentServerInputMessage () {return program().currentServerInputMessage;}                            // Current input message being processed when operating in server mode
  ByteBuffer      currentServerExputMessage () {return program().currentServerExputMessage;}                            // Current output message being created when operating in server mode
  Memory                         mainMemory () {return program().mainMemory;}                                           // Main memory for this program

  void immediateModeCheck ()                                                                                            // Check that code is being executed in immediate mode
   {final String m = "Immediate mode only, cannot be run in delayed execution mode";
    if (!immediate())
     {if (executing != null && executing.traceBack != null) stop(m+" from: "+executing.traceBack); else stop(m);
     }
   }

  void ai ()                                                                                                            // An executing program cannot be extended by adding new data or instructions
   {final I i = executing();
    if (i != null)                                                                                                      // Problem because we are inside an instruction when we should be outside
     {final String s = immediate() ? "immediate" : "delayed";
      final StringBuilder m = new StringBuilder();
      m.append("Allocation within an instruction while executing program: "+programName+", in mode: "+s);
      if (clientServerMode())
       {m.append(", remote area: "+remoteExecutionArea()+", remoteExecutionMode: "+remoteExecutionMode());
       }
      if (i.traceBack != null) m.append("\nInstruction defined at:\n"+i.traceBack+"\n====\n");
      if (inRemoteExecution() != null) m.append("\nIn remote execution defined at:\n"+inRemoteExecution().traceBack+"\n====\n");
      stop(m);
     }
   }

  void in ()                                                                                                            // The code that executes this method must be inside an instruction
   {final I i = executing();
    if (i == null)                                                                                                      // Problem because we are outside an instruction when we should be inside
     {final String s = immediate() ? "immediate" : "delayed";
      final StringBuilder m = new StringBuilder();
      m.append("Attempting to execute code outside an instruction in program: "+programName+", in mode: "+s);
      if (clientServerMode())
       {m.append(", remote area: "+remoteExecutionArea()+", remoteExecutionMode: "+remoteExecutionMode());
       }
      if (inRemoteExecution() != null)
       {m.append("\nIn remote execution defined at:\n"+inRemoteExecution().traceBack+"\n====\n");
       }
      stop(m);
     }
   }

  Program maxSteps (int MaxSteps) {program().maxSteps = MaxSteps; return this;}                                         // Set number of steps

  I            compiling ()      {return program().compiling;}                                                          // Instruction currently being compiled
  I            executing ()      {return program().executing;}                                                          // Instruction currently being executed
  I            compiling (I I)   {return program().compiling = I;}                                                      // Instruction currently being compiled
  I            executing (I I)   {return program().executing = I;}                                                      // Instruction currently being executed

  Stack<Int>        ints ()      {return ints;}
  Stack<Bit>        bits ()      {return bits;}
  Stack<Memory> memories ()      {return memories;}

  int          currentPc ()      {return program().currentPc;}
  int              steps ()      {return program().steps;}
  void               ngv ()      {if (generatingVerilog) stop("Cannot call this function while generating Verilog");}   // The variable is owned by the associated Verilog memory module and so cannot be written to by the main module although the main module can read the value

  Memory       intMemory ()      {return intMemory;}
  Memory       bitMemory ()      {return bitMemory;}

  TreeMap<Integer,Integer> pcConstant () {return pcConstant;}                                                           // Instruction number to variable or memory
  VerilogArrays         verilogArrays () {return verilogArrays;}                                                        // Verilog array definitions
  DumpLocations         dumpLocations () {return dumpLocations;}                                                        // Verilog array definitions

  void    pcConstant (I I, Label Target) {pcConstant().put(I.instructionNumber, Target.offset);}                        // Save a constant label into the instruction to constant map
  void    pcConstant (I I, int   Target) {pcConstant().put(I.instructionNumber, Target);}                               // Save a constant integer into the instruction to constant map

  String          pV (String Text)       {return pad(Text, padVerilog);}                                                // Pad Verilog expressions

//D1 Counter                                                                                                            // Count events during program execution

  static class Counter {int count = 0;}                                                                                 // A mutable counter

  static class Counts                                                                                                   // Counts at a location identified by a string
   {final TreeMap<String,Counter> counts = new TreeMap<>();                                                             // Count at each location

    int size () {return counts.size();}                                                                                 // Number of counted locations

    void inc (String Location)
     {if (Location == null) return;                                                                                     // No location supplied - presumably because tracing information is being suppressed due to its immense size
      if (!counts.containsKey(Location)) counts.put(Location, new Counter());                                           // Only initialize if we have not seen this location before
      counts.get(Location).count++;                                                                                     // Update count
     }

    List<Map.Entry<String, Counter>> entries ()                                                                         // Locations with most counts first
     {final List<Map.Entry<String, Counter>> e = new ArrayList<>(counts.entrySet());
      e.sort((a, b) -> Integer.compare(b.getValue().count, a.getValue().count));
      return e;
     }

    public String toString ()                                                                                           // Print counts
     {final StringBuilder s = new StringBuilder();

      for (Map.Entry<String, Counter> e : entries())                                                                    // Descending order of count
       {s.append(f("%4d\n%s", e.getValue().count, e.getKey()));
        break;                                                                                                          // Print just the first one - one of the ones with the maximum count
       }
      return ""+s;
     }
   }

//D1 Programming                                                                                                        // Program execution structures.

//D2 For loops                                                                                                          // For loops with fixed and variable number of iterations

  abstract class For                                                                                                    // For loop: executed a specified number of times as long as the iterated code requests continuation
   {For (Int Start, Int End)                                                                                            // Execute the loop the specified number of times
     {final Int index = new Int("Index", fast());                                                                       // Make the index a fast integer if requested
      final Bit cont  = new Bit("Continue");
      if (Start != null && fast()) stop("No start value allowed when using fast integer index");                        // Check fast index and start combination
      if (Start == null) index.zero(); else index.set(Start);                                                           // Start index

      if (immediate())                                                                                                  // Immediate execution
       {for(int i = index.i(), N = End.i(); i < N; ++i)                                                                 // Iterate over the specified range
         {body(index, cont.clear());                                                                                    // Execute the loop body
          index.inc();                                                                                                  // Set the index to each element of the specified range
          if (!cont.b()) break;                                                                                         // Terminate the loop unless continuation has been requested
         }
       }
      else                                                                                                              // Machine code
       {final Label start = new Label();                                                                                // Start of for loop code
        final Label   end = new Label();                                                                                // End of for loop code
        final Bit    done = index.ge(End);                                                                              // Start of loop - make sure the index is still in range - we will use the side effect of this instruction in the next instruction
        final I         S = new I(false)                                                                                // Start of loop - make sure the index is still in range
         {void   a()   {if (index.i() >= End.i()) program().pc = end.offset;}                                           // Index out of range. Program counter has already been incremented so we do not need to do it again
          String v()   {return "if ("+bitMemory().writeInt()+" != 0) pc <= "+cawci+"; else pc <= pc + 1;";}             // Terminate loop when index is out of range relying on the side effect of the previous instruction having set target bool
          int traces() {return 0;}
         };
        body(index, cont.clear());                                                                                      // Execute the loop body
        index.inc();                                                                                                    // Increment loop counter
        cont.T();                                                                                                       // Load continue
        final I E = new I(false)
         {void   a()   {program().pc = cont.b() ? start.offset : end.offset;}                                           // Continue execution of the loop as long as requested
          String v()   {return "if ("+bitMemory().read0Int()+" != 0) pc <= "+cawci+"; else pc <= pc + 1;";}
          int traces() {return 0;}
         };
        end.set();                                                                                                      // End of the loop
        pcConstant(S, end);                                                                                             // Set end of loop jump now we know its target
        pcConstant(E, start);                                                                                           // Store jump to restart the loop in the instruction to constants map
       }
     }

    For (int End) {this(null, new Int("End", End));}                                                                    // Execute the loop the specified number of times as long as it returns true
    For (Int End) {this(null,                End);}                                                                     // Execute the loop the specified number of times as long as it returns true

    abstract void body (Int Index, Bit Continue);                                                                       // Body of the for loop - execute while in range and continuation has been requested

    boolean fast () {return false;}                                                                                     // Override for a fast integer as index - but be careful - fast integers quickly increase the die area
   } // For

  abstract class ForCount                                                                                               // For loop for a precomputed number of times
   {ForCount (Int Start, Int End)                                                                                       // Execute the loop the specified number of times
     {final Int index = new Int("Index", fast());                                                                       // Make the index a fast integer rather than a normal integer as it tends to be accessed a lot
      if (Start != null && fast()) stop("No start value allowed when using fast integer index");                        // Check fast index and start combination
      if (Start == null) index.zero(); else index.set(Start);                                                           // Start index

      if (immediate())                                                                                                  // Immediate execution
       {for(int i = index.i(), N = End.i(); i < N; ++i)                                                                 // Iterate over the specified range
         {body(index);                                                                                                  // Execute the loop
          index.inc();                                                                                                  // Increment loop counter
         }
       }
      else                                                                                                              // Machine code
       {final Label start = new Label();                                                                                // Start of for loop code
        final Label   end = new Label();                                                                                // End of for loop code
        final Bit    done = index.ge(End);                                                                              // Start of loop - make sure the index is still in range - we will use the side effect of this instruction in the next instruction
        final I         S = new I(false)                                                                                // Start of loop - make sure the index is still in range
         {void   a()   {if (index.i() >=  End.i()) program().pc = end.offset;}                                          // Index out of range
          String v()   {return "if ("+bitMemory().writeInt()+" != 0) pc <= "+cawci+"; else pc <= pc + 1;";}             // Terminate the loop when the index is out of range. The if statement relies on the side effect of the previous instruction having set the target boolean value
          int traces() {return 0;}
         };
        body(index);                                                                                                    // Execute the loop
        index.inc();                                                                                                    // Increment loop counter
        final I E = new I(false)                                                                                        // Restart loop
         {void   a()   {program().pc = start.offset;}
          String v()   {return "pc <= "+cawci+";";}
          int traces() {return 0;}
         };
        end.set();                                                                                                      // End of the loop
        pcConstant(S, end);                                                                                             // Set end   of loop jump now we know its target
        pcConstant(E, start);                                                                                           // Set start of loop jump now we know its target
       }
     }

    ForCount (Int End)            {this(null,                                   End );}                                 // Execute the loop the specified number of times
    ForCount (int End)            {this(null,                    new Int("End", End));}                                 // Execute the loop the specified number of times
    ForCount (int Start, int End) {this(new Int("Start", Start), new Int("End", End));}                                 // Execute the loop the known number of times

    abstract void body (Int Index);                                                                                     // Body of the for loop - execute while in range and continuation requested

    boolean fast () {return false;}                                                                                     // Override for a fast integer as index - but be careful - fast integers quickly increase the die area
   } // ForCount

  abstract class Until extends For {Until () {super(Integer.MAX_VALUE);}}                                               // Keep going until we are told to stop

//D2 If                                                                                                                 // If then else

  abstract class If                                                                                                     // If statement
   {If (boolean Condition)                                                                                              // A constant that selects code at compile time
     {if (Condition) Then(); else Else();
     }

    If (Bit Condition)
     {if (immediate())                                                                                                  // Immediate execution
       {if (Condition.b()) Then();
        else               Else();
       }
     else                                                                                                               // Machine code
       {final Label lse = new Label();                                                                                  // Start of else
        final Label end = new Label();                                                                                  // End of if
        Condition.T();                                                                                                  // Load target with condition

        final I Then = new I(false)                                                                                     // Jump to else if condition is false
         {void   a() {if (!Condition.b()) program().pc = lse.offset;}
          String v() {return "if ("+bitMemory().read0Int()+" == 0) pc <= "+cawci+"; else pc <= pc + 1;";}
          int traces () {return 0;}
         };
        Then();                                                                                                         // Then body
        final I Else = new I(false)                                                                                     // Jump over else to end
         {void     a() {program().pc  = end.offset;}
          String   v() {return   "pc <= "+cawci+";";}
          int traces() {return 0;}
         };
        lse.set();                                                                                                      // Start of else
        Else();                                                                                                         // Else body
        end.set();                                                                                                      // End of the if statement
        pcConstant(Then, lse);                                                                                          // Set then jump now we know its target
        pcConstant(Else, end);                                                                                          // Set else jump now we know its target
       }
     }

    If (Bint Condition) {this(Condition.b);}                                                                            // If from boolean integer

    abstract void Then ();                                                                                              // Then clause
             void Else () {}                                                                                            // Else clause
   } // If

//D2 Switch                                                                                                             // Execute a block of code chosen by an integer from several such blocks

  abstract class Switch                                                                                                 // Switch statement
   {final int blocks;
    final Int block;

    Switch (int Blocks, Int Block)
     {blocks = Blocks; block = Block;

      if (immediate())                                                                                                  // Immediate execution
       {switchCase(Block.i());
       }
     else                                                                                                               // Delayed execution
       {final Label[]cases = new Label[blocks];                                                                         // Start of each block
        final I    []jumps = new I    [blocks];                                                                         // Instruction to jump to the start of each case
        final Label  end   = new Label();                                                                               // End of switch statement

        new If (block.ge(blocks))                                                                                       // Range check which should be removed in the final product
         {void Then()
           {new I()
             {void     a() {stopIn("Case chosen is not in range:", blocks, block);}
              int traces() {return 0;}
             };
           }
         };

        new I(false)                                                                                                    // Jump to jump which jumps to chosen block
         {void     a() {program().pc += block.i();}
          String   v() {return "pc <= pc + "+block.i()+";";}                                                            //FIX
          int traces() {return 0;}
         };

        for(int i = 0; i < blocks; ++i)                                                                                 // An indexable sequence of same sized jump instructions which jump to the case block in question
         {final int b = i;                                                                                              // Finalize current block
          cases[i] = new Label();
          jumps[i] = new I(false)                                                                                       // Jump to start of chosen block
           {void     a() {program().pc = cases[b].offset;}
            String   v() {return "pc <= "+cawci+"; else pc <= pc + 1;";}                                                //FIX
            int traces() {return 0;}
           };
         }

        for(int i = 0; i < blocks; ++i)                                                                                 // Block of code processing each case
         {cases[i] = new Label();
          switchCase(i);
          final I e = new I(false)                                                                                      // Jump to end after executing chosen block
           {void     a() {program().pc = end.offset;}
            String   v() {return "pc <= "+cawci+"; else pc <= pc + 1;";}                                                //FIX
            int traces() {return 0;}
           };
          pcConstant(e, end);                                                                                           // Set end jump now we know its target
         }
        end.set();                                                                                                      // End of the switch statement
        for(int i = 0; i < blocks; ++i) pcConstant(jumps[i], cases[i]);                                                 // Set jumps now we know their targets
       }
     }

    abstract void switchCase (int Case);                                                                                // Generate the code for this case
   } // Switch

//D2 Server, Client Local If                                                                                            // If Server|Client|Local execution

  abstract class IfS                                                                                                    // If statement to locate server, client or local execution mode. Having a specific if statement to detect this situation avoids having to declare an extra variable
   {IfS ()
     {if (immediate())                                                                                                  // Immediate execution
       {if (condition()) Then();
        else             Else();
       }
     else                                                                                                               // Machine code
       {final Label lse = new Label();                                                                                  // Start of else
        final Label end = new Label();                                                                                  // End of if

        final I Then = new I(false)                                                                                     // Jump to else if condition is false
         {void   a() {if (!condition()) program().pc = lse.offset;}
          String v()
           {return "if (0) pc <= "+cawci+"; else pc <= pc + 1;";   // FIX ME
           }
          int traces () {return 0;}
         };
        Then();                                                                                                         // Then body
        final I Else = new I(false)                                                                                     // Jump over else to end
         {void     a() {program().pc  = end.offset;}
          String   v() {return   "pc <= "+cawci+";";}
          int traces() {return 0;}
         };
        lse.set();                                                                                                      // Start of else
        Else();                                                                                                         // Else body
        end.set();                                                                                                      // End of the if statement
        pcConstant(Then, lse);                                                                                          // Set then jump now we know its target
        pcConstant(Else, end);                                                                                          // Set else jump now we know its target
       }
     }
    abstract void Then ();                                                                                              // Then clause
             void Else () {}                                                                                            // Else clause

    abstract boolean condition();
   } // IfSLC

  abstract class IfServer extends IfS{boolean condition() {return remoteExecutionMode()==RemoteExecution.Modes.Server;}}// If statement to locate server code
  abstract class IfClient extends IfS{boolean condition() {return remoteExecutionMode()==RemoteExecution.Modes.Client;}}// If statement to locate client code
  abstract class IfLocal  extends IfS{boolean condition() {return remoteExecutionMode()==RemoteExecution.Modes.Local ;}}// If statement to locate local code

//D1 Computable                                                                                                         // Computable operations on boolean and integer data

  interface Computable extends Comparable<Computable>                                                                   // Permits Bit, Int, Bint, Memory.Ref
   {default int compareTo(Computable that)
     {if (this instanceof Bit b) return that instanceof Bit B ? Integer.compare(b.id, B.id) : -1;                       // Bits precede all other types
      if (that instanceof Bit  ) return                                                       +1;                       // Non-Bits follow Bits

      return Integer.compare(key(this), key(that));                                                                     // Compare all other types
     }

    private static int key(Computable c)                                                                                // Integer comparison key from all types
     {return switch(c)
       {case Bit        b -> b.id;                                                                                      // Bit's own ID
        case Int        i -> i.id;                                                                                      // Integer's own ID
        case Bint       b -> b.i.id;                                                                                    // Bint's underlying Int ID
        case Memory.Ref r -> r.base.id;                                                                                 // Reference's base Int ID
        default -> {stop("Unknown class extending Computable"); yield -1;}                                              // Other classes are in error
       };
     }
   }

  Computable[]computables(Computable...C) {return C;}                                                                   // An array of something we can compute with

//D2 Boolean values                                                                                                     // Operations on boolean values

  final class Bit implements Computable                                                                                 // A boolean value that can be computed with
   {boolean              i = false;                                                                                     // Value of the boolean
    boolean              v = false;                                                                                     // Whether the current value of the integer is valid or not
    boolean             nd = false;                                                                                     // If true the boolean should not be dumped because it represents the validity of an integer variable and no such determination is possible in the Verilog code.
    final int           id = program().nextBitId++;                                                                     // Unique id for Bit
    final boolean      top = callerName() == "code";                                                                    // A declaration at the top level
    boolean             in = false;                                                                                     // An input wire if true and named and at the top
    boolean            out = false;                                                                                     // An output register if true and named and at the top
    final boolean constant;                                                                                             // A  constant if true and this should not be modified
    boolean           fast = false;                                                                                     // Make this bit into an individual Verilog register to shorten the access path at the cost of increasing the number of individual registers.
    String            name = null;                                                                                      // The name of the variable
    String       traceBack = suppressLocateVars ? null : traceBack();                                                   // The location in the code at which this bit was declared
    long             areas = 0;                                                                                         // The area within the first 64 areas whose data has contributed to this bit

    enum Ops {and, del, eq, flip, ne, or, set};                                                                         // Boolean operation classification by argument types

    Bit ()                       {ai();  del(false);      bits().push(this); constant = false;}                         // Constructors. Set newly constructed integers to invalid and minus one
    Bit (boolean I)              {ai();  i = I; v = true; bits().push(this); constant = true;}                          // Constant because a constant was supplied during construction
    Bit (Bit     I)              {ai();  ie(Ops.set, I);  bits().push(this); constant = false;}

    Bit (String Name)            {this();  name = Name; out = top;}                                                     // Constructor with name supplied. Output register if it is at the top
    Bit (String Name, boolean I) {this(I); name = Name; in  = top;}                                                     // Input wire if we know its value at the start and it is at the top
    Bit (String Name, Bit     I) {this(I); name = Name; out = top;}                                                     // Output register if its value is unknown at the start and is at the top

    Bit (Constant C)                          {ai();  del(false);     bits().push(this); constant = true;}              // Constructors. Set newly constructed integers to invalid and minus one
    Bit (Constant C,  Bit     I)              {ai();  ie(Ops.set, I); bits().push(this); constant = true;}

    Bit (Constant C,  String Name)            {this(C);    name = Name; out = top;}                                     // Constructor with name supplied. Output register if it is at the top
    Bit (Constant C,  String Name, Bit     I) {this(C, I); name = Name; out = top;}                                     // Output register if its value is unknown at the start and is at the top

    static class Constant {};                                                                                           // Indicate that the variable can only be set once

    boolean      b ()            {x(); return i;}
    void         x ()            {if (!v) variableNotSet("Bit", name, id, constant, traceBack);}                        // Check a value has been set for the boolean

    Bit        set ()            {return ie(Ops.set,  true); }                                                          // Boolean operations which modify the target
    Bit        set (boolean I)   {return ie(Ops.set,  I);    }
    Bit        set (Bit     I)   {return ie(Ops.set,  I);    }
    Bit      clear ()            {return ie(Ops.set,  false);}
    Bit        del (boolean I)   {return ie(Ops.del,  I);    }
    Bit       flip ()            {return ie(Ops.flip);       }
    Bit       Flip ()            {return dup().flip();}
    Bit         ne (Bit     I)   {return ie(Ops.ne,  I);}
    Bit         ne (boolean I)   {return ie(Ops.ne,  I);}
    Bit         or (Bit     I)   {return ie(Ops.or,  I);}                                                               // "Or" without short circuit. Modifies the target.
    Bit        and (Bit     I)   {return ie(Ops.and, I);}                                                               // "And" without short circuit. Modifies the target.
    Bit         Or (Bit     I)   {return dup().or (I);}                                                                 // "Or" without short circuit. Does not modify the target
    Bit        And (Bit     I)   {return dup().and(I);}                                                                 // "And" without short circuit. Does not modify the target
    Bit        dup ()            {return new Bit(this);}                                                                // Duplicate a boolean so that the duplicated version can be modified without modifying the original
                                                                                                                        // Execute as an instruction because these are the building blocks of the chip with which we wish to construct the algorithm
    Bit ie (Ops Op)        {       T();   new I() {void a() {ex(Op  );} String v() {return ev(Op);}}; W(); return this;}
    Bit ie (Ops Op, Bit I) {I.S(); T(Op); new I() {void a() {ex(Op,I);} String v() {return eV(Op);}}; W(); return this;}
    Bit ie (Ops Op, boolean I)
     {T(Op);
      new I() {void a() {ex(Op, I);} String v() {return eV(Op, I);}};
      W();
      return this;
     }

    int        pc () {return currentPc();}                                                                              // Address of instruction
    void setValid () {v = true;}                                                                                        // Mark a bit as valid

    String registerName (int R)                                                                                         // Register name for bit memory name from number
     {return switch (R)
       {case 0  -> bitMemory().read0Int();
        case 1  -> bitMemory().read1Int();
        case 2  -> bitMemory().read2Int();
        default -> {stop("Register must be from 0-2 not:", R); yield null;}
       };
     }

    abstract class LoadSourceOrTarget
     {LoadSourceOrTarget(String Label, Bit B, int Register, boolean LoadValue)                                          // Load source or target value via id of boolean
       {final Memory  m = bitMemory();                                                                                  // Memory to be read from
        final String mi = pV(m.readWriteIndex());                                                                       // Index
        final String mv = pV(m.read0Int());                                                                             // Value
        final String ms = pV(registerName(Register));                                                                   // Value

        new I()                                                                                                         // Load index of variable if requested
         {final String c = pV(cawci);
          void   a() {m.readWriteIndex = id;      jTrace(f("%8d BST1-"+Label+" "+mi+" = %8d",  pc(), id));}
          String v() {return mi+" <= "+c+";"+     vTrace(  "%8d BST1-"+Label+" "+mi+" = %8d", "pc",  c  );}
         }.c(id);                                                                                                       // Id of variable being addressed by these instructions

        if (LoadValue)                                                                                                  // Load value if requested
         {new I()                                                                                                       // Load source value
           {void   a() {if (m.read0Int == (B.i ? 1 : 0)) wastedReads.inc(traceBack);                                    // Only two values so there are bound to be collisions
                        m.read0Int = B.i ? 1 : 0; jTrace(f("%8d BST2-"+Label+" "+mv+" %8d",  pc(),  B.i ? 1 : 0));}
            String v() {return                    vTrace(  "%8d BST2-"+Label+" "+mv+" %8d", "pc",   m.memory(mi));}
           };
         }

        if (LoadValue && Register > 0)                                                                                  // Load value into source register if requested to prevent subsequent load of other registers from overwriting This value,  As the target uses the common memory registers, loads of target must be done last before an instruction is executed.
         {new I()                                                                                                       // Load source value
           {void   a() {loadValue(B.i);           jTrace(f("%8d BST3-"+Label+" "+ms+" %8d",  pc(),  B.i ? 1 : 0));}
            String v() {return ms+" <= "+mv+"; "+ vTrace(  "%8d BST3-"+Label+" "+ms+" %8d", "pc",   m.memory(mi));}
           };
         }
       }
      abstract void loadValue (boolean V);                                                                              // Override to record the value of the variable
     } // LoadSourceOrTarget

    void S ()                                                                                                           // Address source boolean value and load its value
     {new LoadSourceOrTarget("S", this, 1, true)
       {void loadValue(boolean V) {sourceBit(V);}
       };
     }

    void T ()       {T(true);}                                                                                          // Ops that do need the target value to be loaded before instruction execution
    void T (Ops Op) {T(Op != Ops.del && Op != Ops.set);}                                                                // Ops that do not need the target value to be loaded before instruction execution

    void T (boolean LoadValue)                                                                                          // Load target index and optionally value at that index
     {new LoadSourceOrTarget("T", this, 0, LoadValue)
       {void loadValue(boolean V) {bitMemory().read0Int = V ? 1 : 0;}
       };
     }

    void W ()                                                                                                           // Write result back into variable assuming that the index to write at has already been set
     {if (constant && v) stopIn("Attempting to modify a constant bit:", name, "Defined at:", traceBack);                // Check that we are not about to update a constant again
      final Bit     b = this;
      final Memory  M = bitMemory();
      final boolean x = immediate();

      new I()                                                                                                           // Lower  right enable - which could be merged with the next instruction
       {void   a()
         {if (!x) M.units[M.readWriteIndex] = M.writeInt;
                           M.writeIntEnable = false;        jTrace(f("%8d Disable write bit", currentPc()));            // Finished write in Java
         }
        String v() {return M.writeIntEnable() + " <= 0; "+  vTrace(  "%8d Disable write bit", "pc");}                   // Finishes write in Verilog
       };
     }

    boolean  targetBit ()          {return bitMemory.read0Int != 0;}
    boolean  sourceBit ()          {return bitMemory.read1Int != 0;}

    void    targetBit (boolean V)  {ngv(); i = V; bitMemory.writeInt  = V ? 1 : 0; bitMemory.writeIntEnable = true;}    // Currently bits are stored wastefully as integers hoping that Yosys will remove unused paths
    void    sourceBit (boolean V)  {ngv();        bitMemory.read1Int  = V ? 1 : 0;}

    Bit ex (Ops Op)                                                                                                     // Execute a monadic boolean operation
     {executingCheck();
      v = true;
      switch(Op)
       {case flip -> {x(); targetBit(!targetBit());}
        default   -> Test.stop("Op not implemented:", Op);
       }
      if (!suppressAreaToVarChecks) bitFromMemoryLastUsedHere();                                                        // Track where this variable last used results from the memories from whence came its data
      jtrace(""+Op);
      return this;
     }

    Bit ex (Ops Op, boolean I)                                                                                          // Execute a dyadic boolean operation on a constant
     {executingCheck();
      v = true;
      switch (Op)
       {case set -> {     targetBit(I);}
        case del -> {     targetBit(I); v = false;}                                                                     // Mark the bit as having no defined value
        case eq  -> {x(); targetBit(targetBit() == I);}
        case ne  -> {x(); targetBit(targetBit() != I);}
        case and -> {x(); targetBit(targetBit() && I);}
        case or  -> {x(); targetBit(targetBit() || I);}
        default  -> Test.stop("Op not implemented:", Op);
       }
      if (!suppressAreaToVarChecks) bitFromMemoryLastUsedHere();                                                        // Track where this variable last used results from the memories from whence came its data
      jtrace(""+Op);
      return this;
     }

    Bit ex (Ops Op, Bit I)                                                                                              // Execute a dyadic boolean operation on a variable
     {executingCheck();
      I.x();
      return ex(Op, I.i);
     }

    String ev (Ops Op)                                                                                                  // Execute a monadic boolean operation
     {final StringBuilder s = new StringBuilder();
      switch(Op)
       {case flip -> {s.append("("+bitMemory().writeInt() + ") == 0 ? 1 : 0");}
        default   -> Test.stop("Op not implemented:", Op);
       }
      return vtrace(""+Op, s);                                                                                          // Trace the operation
     }

    String eV (Ops Op)            {return eV(Op, bitMemory().read1Int());}                                              // Dyadic boolean operation against memory
    String eV (Ops Op, boolean I) {return eV(Op, I ? "1" : "0");}                                                       // Dyadic boolean operation against constant

    String eV (Ops Op, String Source)                                                                                   // Execute a dyadic boolean operation
     {final StringBuilder s = new StringBuilder();
      final String S = Source;
      final String T = bitMemory().writeInt();
      switch (Op)
       {case set -> {s.append(              S              );}
        case del -> {s.append(              S              );}
        case eq  -> {s.append("("+T+" == "+ S + ") ? 1 : 0");}
        case ne  -> {s.append("("+T+" != "+ S + ") ? 1 : 0");}
        case and -> {s.append("("+T+" && "+ S + ") ? 1 : 0");}
        case or  -> {s.append("("+T+" || "+ S + ") ? 1 : 0");}
        default  -> Test.stop("Op not implemented:", Op);
       }
      return vtrace(""+Op, s);                                                                                          // Trace the operation
     }

    String vtrace (String Label, StringBuilder Value)                                                                   // Trace a Verilog boolean operation
     {final Memory  M = bitMemory();
      final String id = M.readWriteIndex();
      return M.writeInt() + " <= "+Value+";"+" "+M.writeIntEnable()+" <= 1; "+
      vTrace(  "%8d bitOperation-"+Label+" %8d = %8d",  "pc",        id,  ""+Value);
     }

    void jtrace (String Label)                                                                                          // Trace a Java    boolean operation
     {jTrace(f("%8d bitOperation-"+Label+" %8d = %8d",  currentPc(), id, bitMemory().writeInt));
     }

    public String toString ()                                                                                           // Print the boolean
     {final String N = name == null ? "unnamed"  : name;
      final String V = !v           ? "not set"  : i ? "true" : "false";
      final String C = constant     ? "Constant" : "";
      if (!clientServerMode) return C+"Bit: "+N+"("+id+") = "+V;
      final String m = C+"Bit: "+N+"("+id+") = "+V;
      return !clientServerMode ? m : m+", mode: "+remoteExecutionMode()+", area: "+remoteExecutionArea();
     }

    Bit ok (boolean Value)                                                                                              // Memory trace from Java makes this test redundant in Verilog if the Verilog trace matches the Java trace and so there will be an empty instruction generated in the Verilog to "regulate the service"
     {final Bit got = this;
      new I()
       {void a()
         {if (!got.v) stopIn("Invalid Bit being tested:", got);
          if (got.i != Value) {errIn("Wrong value for Bit, got:", got, ", expected:", Value); Test.ok(false);}
         }
        String v()   {return "/* Bit ok(boolean) */";}
        int traces() {return 0;}
       };
      return this;
     }
    Bit ok () {return ok(true);}                                                                                        // Default for ok is that the value of the bit is "true"

    Bit ok (Bit Value)                                                                                                  // Memory trace from Java makes this test redundant in Verilog if the Verilog trace matches the Java trace  and so there will be an empty instruction generated in the Verilog to "regulate the service"
     {final Bit got = this;
      if (immediate() && !Value.v) stop("Invalid expected Bit has been supplied for testing");
      new I()
       {void a()
         {if (!got.v) stop("Invalid Bit being tested at:", executing().instructionLocation());
          Test.ok(got.b(), Value.b());
          if (got.i != Value.i) {errIn("Wrong value for Bit, got:", got, ", expected:", Value); Test.ok(false);}
         }
        String v() {return "/* Bit ok(Bit) */";}
        int traces () {return 0;}
       };
      return this;
     }

    boolean nio () {return !in && !out;}                                                                                // Not an input wire or an output register

    void bitFromMemoryLastUsedHere() {new VarFromMemoryLastUsedHere() {long areas() {return areas;}};}                  // Record the last location at which a variable used data obtained from a memory area
   } // Bit

//D2 Integer values                                                                                                     // Operations on integer values

  class Int implements Computable                                                                                       // An integer value - not final because of "fast ints".
   {int                  i = 0;                                                                                         // Value of the integer
    boolean              v = false;                                                                                     // Whether the current value of the integer is valid or not
    String            name = null;                                                                                      // The name of the variable
    final int           id = program().nextIntId++;                                                                     // Unique id for Int
    final boolean      top = callerName() == "code";                                                                    // A declaration at the top level
          boolean       in = false;                                                                                     // An input wire: named at the top and set by the constructor to a constant
          boolean      out = false;                                                                                     // An output register named at the top and set by the constructor to the value of a variable
    final boolean constant;                                                                                             // A  constant if true and this should not be modified
    final String traceBack = suppressLocateVars ? null : traceBack();                                                   // The code location at which this integer was created
    int nr0, nr1, nr2, nw, dup, reads, writes, bint;                                                                    // Number of reads and writes via instruction processing, number of duplications, number of reads and writes outside instructions
    final boolean     fast;                                                                                             // Make this integer into an individual Verilog register to shorten the access path at the cost of increasing the number of individual registers.
    final int       fastId;                                                                                             // Unique id for fast integer
    long             areas = 0;                                                                                         // The area within the first 64 areas whose data has contributed to this integer

    Int ()           {ai(); fast = false; fastId = -1; del(0);          ints().push(this); constant = false;}           // Constructors without name. Invalidate the integer. The invalidation is done in such a way as to make the instruction trace sequences for Java and Verilog match. Recall that the Verilog integers do not carry a valid flag with them as this would be a waste of resources given that the correctness of the algorithm has already been established by successfully executing the tests associated with the Java version . The integers used in the Java version do carry a valid flag which has been helpful in validating the correctness of this implementation of the btree algorithm before handing it off to Verilog.
    Int (int I)      {ai(); fast = false; fastId = -1; i = I; v = true; ints().push(this); constant = true; }           // Set the new integer to a known value at this point in the code
    Int (Int I)      {ai(); fast = false; fastId = -1; ie(Ops.set, I);  ints().push(this); constant = false;}           // Set the new integer to a specified value at this point in the code

    Int (String Name)        {this();  name = Name; out = top;}                                                         // Constructor with name supplied. Output register if it is at the top
    Int (String Name, int I) {this(I); name = Name; in  = top;}                                                         // Input wire if we know its value at the start and it is at the top
    Int (String Name, Int I) {this(I); name = Name; out = top;}                                                         // Output register if its value is unknown at the start and is at the top

    Int (Constant C)        {ai(); fast = false; fastId = -1; del(0);         ints().push(this); constant = true;}      // Unnamed constant that will only accept the next value set into it
    Int (Constant C, Int I) {ai(); fast = false; fastId = -1; ie(Ops.set, I); ints().push(this); constant = true;}      // Set the new integer to a specified value at this point in the code
    Int (Constant C, String Name)        {this(C);    name = Name; out = top;}                                          // Constructor with name supplied. Output register if it is at the top
    Int (Constant C, String Name, Int I) {this(C, I); name = Name; out = top;}                                          // Output register if its value is unknown at the start and is at the top

    Int (String Name, boolean Fast)                                                                                     // Create a fast integer.  A fast integer is held in a register rather than memory
     {ai(); name = Name; fast = Fast; fastId = Fast ? program().nextFastIntId++ : -1;
      ie(Ops.zero);
      ints().push(this);
      constant = false;
     }

    static class Constant {};                                                                                           // Indicate that the variable can only be set once

    int        i ()       {x();   reads++;  return i;}                                                                  // Get current value
    int        i (int I)  {i = I; writes++; return i;}                                                                  // Set current value value
    void       x ()       {if (!v) variableNotSet("Int", name, id, constant, traceBack);}                               // Check a value has been set for the integer
    int     in0j ()       {return fast ? i()                   : intMemory().read0Int;}                                 // Java value of integer retrieved either from the memory used for integers or from the array of fast integers
    int     in1j ()       {return fast ? i()                   : intMemory().read1Int;}                                 // Java value of integer retrieved either from the memory used for integers or from the array of fast integers
    int     in2j ()       {return fast ? i()                   : intMemory().read2Int;}                                 // Java value of integer retrieved either from the memory used for integers or from the array of fast integers
    int      onj ()       {return fast ? i()                   : intMemory().writeInt;}                                 // Java value of integer to be written into memory or into the fast integers array
    String  in0v ()       {return fast ? "fastInts["+cawci+"]" : intMemory().read0Int();}                               // Verilog name of integer retrieved either from the memory used for integers or from the array of fast integers
    String  in1v ()       {return fast ? "fastInts["+cawci+"]" : intMemory().read1Int();}                               // Verilog name of integer retrieved either from the memory used for integers or from the array of fast integers
    String  in2v ()       {return fast ? "fastInts["+cawci+"]" : intMemory().read2Int();}                               // Verilog name of integer retrieved either from the memory used for integers or from the array of fast integers
    String   onv ()       {return fast ? "fastInts["+cawci+"]" : intMemory().writeInt();}                               // Verilog name of integer to be written into memory or into the fast integers array

    enum Ops                                                                                                            // Possible integer operations
     {abs, add, add2, dec, del, div, down, eq,  ez,   ge,  gt, inc, le, lt,
      max, min, mod,  mul, neg, ne,  nz,   set, sqrt, sub, up, zero
     };

    Int   abs ()       {return ie(Ops.abs    );}
    Int   add (int  I) {return ie(Ops.add , I);}
    Int   add (Int  I) {return ie(Ops.add , I);}
    Int  add2 (Int  I) {return ie(Ops.add2, I);}
    Int   dec ()       {return ie(Ops.dec    );}
    Int   del (int  I) {return ie(Ops.del,  I);}
    Int   div (int  I) {return ie(Ops.div , I);}
    Int   div (Int  I) {return ie(Ops.div , I);}
    Int  down ()       {return ie(Ops.down   );}
    Int  down (int I)  {return ie(Ops.down, I);}
    Int  down (Int I)  {return ie(Ops.down, I);}
    Int   inc ()       {return ie(Ops.inc    );}
    Int   max (int  I) {return ie(Ops.max,  I);}
    Int   max (Int  I) {return ie(Ops.max,  I);}
    Int   min (int  I) {return ie(Ops.min , I);}
    Int   min (Int  I) {return ie(Ops.min , I);}
    Int   mod (int  I) {return ie(Ops.mod , I);}
    Int   mod (Int  I) {return ie(Ops.mod , I);}
    Int   mul (int  I) {return ie(Ops.mul , I);}
    Int   mul (Int  I) {return ie(Ops.mul , I);}
    Int   neg ()       {return ie(Ops.neg    );}
    Int   set (int  I) {return ie(Ops.set , I);}
    Int   set (Int  I) {return ie(Ops.set , I);}
    Int   set (Bint I) {return ie(Ops.set , I.i());}
    Int  sqrt ()       {return ie(Ops.sqrt   );}
    Int   sub (int  I) {return ie(Ops.sub , I);}
    Int   sub (Int  I) {return ie(Ops.sub , I);}
    Int    up ()       {return ie(Ops.up     );}
    Int    up (int I)  {return ie(Ops.up,   I);}
    Int    up (Int I)  {return ie(Ops.up,   I);}
    Int  zero ()       {return ie(Ops.zero   );}

    Int ie (Ops Op)                                                                                                     // Create an instruction that can either be executed immediately one by one or later en masse
     {T(Op);                                                                                                            // Load target if necessary
      new I() {void a() {ex(Op);} String v() {return ev(Op);}}.c(this);                                                 // Instruction embodying the operation
      W();                                                                                                              // Write result of operation
      return this;
     }

    Int ie (Ops Op, Int I)                                                                                              // Create an instruction that can either be executed immediately one by one or later en masse
     {if (fast && I.fast) stop("Only one fast integer allowed, Cannot process two fast integers in this operation");    // There is only one variable component per instruction which can be used to hold the index of the target or the source  but not both. Variables have to be indexed else place and route becomes impossible.  Fast integer registers have to be few in number to avoid the same problem.
      I.S();                                                                                                            // Load source
      T(Op);                                                                                                            // Load target if necessary
      final I i = new I() {void a() {ex(Op, I);} String v() {return ev(Op, I);}}.c(this).c(I);                          // Instruction embodying the operation
      W();                                                                                                              // Write result of operation
      return this;
     }

    Int ie (Ops Op, int I)                                                                                              // Selectively loaded target, store constant for this instruction in the constants map
     {if (fast) stop("Fast integer not allowed in this operation");                                                     // There is only one variable component per instruction and it is being used to hold the immediate value
      T(Op);                                                                                                            // Instruction to load target details if needed for the operation otherwise just the index of the target as in the cases of set and del
      final I i = new I() {void a() {ex(Op, I);} String v() {return ev(Op, I);}}.c(I);                                  // Perform operation using integer stored in constants array indexed by program counter
      W();                                                                                                              // Write results back into a variable
      return this;                                                                                                      // The current integer
     }

    String registerName (int R)                                                                                         // Register name for integer memory name from number
     {return switch (R)
       {case 0  -> intMemory().read0Int();
        case 1  -> intMemory().read1Int();
        case 2  -> intMemory().read2Int();
        default -> {stop("Register must be from 0-2 not:", R); yield null;}
       };
     }

    void incUsage (int R)                                                                                               // Show how a register was used
     {switch (R)
       {case 0  -> nr0++;
        case 1  -> nr1++;
        case 2  -> nr2++;
        default -> {stop("Register must be from 0-2 not:", R);}
       };
     }

    abstract class LoadSourceOrTarget                                                                                   // Set index and values of memory for integer variables
     {LoadSourceOrTarget(String Label, int Register, boolean LoadValue)                                                 // The value should not be set for operations where the target already contains the value to store
       {if (fast) return;                                                                                               // Bypass for integers held in registers
        final Memory  m = intMemory();                                                                                  // Value register
        final String mi = pV(m.readWriteIndex());                                                                       // Index register
        final String mv = pV(m.read0Int());                                                                             // Value register
        final String ms = pV(registerName(Register));                                                                   // Saved value register

        final String f1 = "%8d ILST1-"+Label+" "+mi+" = %8d";                                                           // Load index
        final String f2 = "%8d ILST2-"+Label+" "+mv+" = %8d";                                                           // Load value
        final String f3 = "%8d ILST3-"+Label+" "+ms+" = %8d";                                                           // Transfer to source register

        final I index = new I()                                                                                         // Load index of integer
         {final String c = mi + pV(" <= "+cawci+";");
          void   a() {m.readWriteIndex = id;   jTrace(f(f1,  pc(), id)  );}
          String v() {return c+" "+            vTrace(  f1, "pc",  cawci);}
         }.c(id);                                                                                                       // Id of variable being addressed by these instructions is saved in the PC constant table to allow it to be used on this instruction

        if (LoadValue)
         {new I()                                                                                                       // Value of integer
           {void   a() {if (m.read0Int == i()) wastedReads.inc(traceBack);                                              // Track wasted reads
                        m.read0Int = i();      jTrace(f(f2,  pc(), lui(i))); incUsage(Register);}
            String v() {return                 vTrace(  f2, "pc",  m.memory(mi));}                                      // The memory module loads the corresponding value field automatically at the end of this instruction cycle
           };
         }

        if (LoadValue && Register > 0) new I()                                                                          // Transfer integer read into a source register if necessary to preserve its value after reading the target or another source operand. To preserve the value of the target it must be read last
         {void   a() {loadValue(i());          jTrace(f(f3,  pc(), lui(i)));}
          String v() {return ms+" <= "+mv+"; "+vTrace(  f3, "pc",  m.memory(mi));}
         };
       }

      int pc () {return currentPc();}                                                                                   // Address of this instruction
      abstract void loadValue(int V);                                                                                   // Override to save the current value of the integer variable
     } // LoadSourceOrTarget

    void S ()                                                                                                           // Address first source integer and load its value
     {new LoadSourceOrTarget("S1", 1, true)
       {void loadValue(int V) {sourceInt(V);}
       };
     }

    void S2 ()                                                                                                          // Address second source integer and loads its value
     {new LoadSourceOrTarget("S2", 2, true)
       {void loadValue(int V) {source2Int(V);}
       };
     }

    void T () {T(true);}                                                                                                // Address target and load its value
    void T (Ops Op) {T(Op != Ops.set && Op != Ops.del && Op != Ops.zero);}                                              // These targets do not need the target value to be preloaded before the instruction starts

    void T (boolean LoadValue)                                                                                          // Address target optionally loading its value
     {new LoadSourceOrTarget("T", 0, LoadValue)
       {void loadValue(int V) {intMemory().read0Int = V;}
       };
     }

    void W (boolean Start, boolean Finish)                                                                              // Optionally start and optionally Finish a write cycle
     {if (constant && v) stopIn("Attempting to modify a constant integer:", name, "Defined at:", traceBack);            // Check that we are not about to update a constant again
      if (fast) return;                                                                                                 // Bypass for integers held in registers
      final Int     w = this;                                                                                           // Set index locating the integer to be written to
      final Memory  M = intMemory();
      final boolean x = immediate();

      if (Start) new I()                                                                                                // Set write integer enable to start the write into integer memory cycle
       {void   a() {       M.writeIntEnable        = true;  jTrace(f("%8d Start write int "+id, currentPc()));}
        String v() {return M.writeIntEnable() + " <= 1; "+  vTrace(  "%8d Start write int "+id, "pc"        );}
       };

      if (Finish) new I()                                                                                               // Clear write integer enable to finish the write into integer memory cycle
       {void   a() {if (!x) M.units[M.readWriteIndex] =  M.writeInt;                                                    // Update java version of integer memory
                           M.writeIntEnable        = false; jTrace(f("%8d Finish write int "+id, currentPc()));}
        String v() {return M.writeIntEnable() + " <= 0; "+  vTrace(  "%8d Finish write int "+id, "pc"        );}
       };
     }

    void  W () {W(false, true);}                                                                                        // Finish a write to integer memory cycle
    void TW () {T(false); W(true, true);}                                                                               // Load the target index of an integer value and write its value assuming that the value to be written has already been loaded into the write integer register

    int      targetInt () {return fast ? i() : intMemory().read0Int;}                                                   // Load integer value either directly or indirectly from memory
    int      sourceInt () {return fast ? i() : intMemory().read1Int;}
    int     source2Int () {return fast ? i() : intMemory().read2Int;}
    void     targetInt (int V)
     {ngv(); i(V);
      if (!fast)
       {final Memory M = intMemory();
        if (!immediate() && M.units[M.readWriteIndex] == M.writeInt) wastedWrites.inc(traceBack);
        M.writeInt = V; M.writeIntEnable = true;
       }
     }
    void     sourceInt (int V) {ngv(); i(V); if (!fast) {intMemory().read1Int = V; }}
    void    source2Int (int V) {ngv(); i(V); if (!fast) {intMemory().read2Int = V; }}

    Int ex (Ops Op)                                                                                                     // Execute a monadic integer operation
     {executingCheck();
      if (Op != Ops.zero) x();                                                                                          // Check that the source of the operation exists if there is a source
      v = true;
      switch(Op)
       {case inc  -> {targetInt(targetInt()   + 1);}
        case dec  -> {targetInt(targetInt()   - 1);}
        case up   -> {targetInt(targetInt()  << 1);}
        case down -> {targetInt(targetInt() >>> 1);}
        case sqrt -> {targetInt((int)Math.sqrt(targetInt()));}
        case neg  -> {targetInt(- targetInt());}
        case abs  -> {targetInt(targetInt() < 0 ? -targetInt() : targetInt());}
        case zero -> {targetInt(0);}
        default   -> stop("Op not implemented:", Op);
       }
      if (!suppressAreaToVarChecks) intFromMemoryLastUsedHere();                                                        // Track where this variable last used results from the memories from whence came its data
      jtrace();
      return this;
     }

    Int ex (Ops Op, int I)                                                                                              // Execute a dyadic integer operation on a constant
     {executingCheck();
      v = true;
      switch (Op)
       {case set  -> {     targetInt(              I);}
        case del  -> {     targetInt(              I); v = false;}                                                      // Mark the integer as having no defined value. The undefined value permits a constant to receive the next value assigned to it.
        case add  -> {x(); targetInt(targetInt() + I);}
        case sub  -> {x(); targetInt(targetInt() - I);}
        case mul  -> {x(); targetInt(targetInt() * I);}
        case div  -> {x(); targetInt(targetInt() / I);}
        case mod  -> {x(); targetInt(targetInt() % I);}
        case add2 -> {x(); targetInt(targetInt() + I + I);}
        case down -> {x(); targetInt(targetInt() >>>   I);}
        case up   -> {x(); targetInt(targetInt() <<    I);}
        case min  -> {x(); targetInt(targetInt() <     I ? targetInt() : I);}
        case max  -> {x(); targetInt(targetInt() >     I ? targetInt() : I);}
        default   -> stop("Op not implemented:", Op);
       }
      if (!suppressAreaToVarChecks) intFromMemoryLastUsedHere();                                                        // Track where this variable last used results from the memories from whence came its data
      jtrace();
      return this;
     }

    Int ex (Ops Op, Int I)                                                                                              // Execute a monadic integer operation on a variable
     {executingCheck();
      I.x();
      areas |= I.areas;                                                                                                 // The target might now be dependent on memory used to create the source value
      return ex(Op, I.i());
     }

    String ev (Ops Op)                                                                                                  // Execute a monadic integer operation in Verilog
     {final String        n = in0v();                                                                                   // Name of the variable in Verilog
      final StringBuilder s = new StringBuilder();
      switch(Op)
       {case inc  -> {s.append(n+" + 1");}
        case dec  -> {s.append(n+" - 1");}
        case up   -> {s.append(n+"<< 1");}
        case down -> {s.append(n+">> 1");}                                                                              // Integers are non negative to simplify silicon compiler
        case sqrt -> {s.append("sqrt("+n+")");}
        case neg  -> {s.append("-"    +n);}
        case abs  -> {s.append("(("   +n+" < 0) ? -"+n+" : "+n+")");}
        case zero -> {s.append("0");}
        default   -> stop("Op not implemented:", Op);
       }
      return vExecuteAndTrace(""+s);
     }

    String ev (Ops Op, int I)                                                                                           // Execute a monadic integer operation on a constant
     {final String        n = in0v(), c = pV(cawci);                                                                    // The constant will be stored in the instruction to constant map so it cannot be used to address a fast integer target
      final StringBuilder s = new StringBuilder();
      switch (Op)
       {case set  -> {s.append(         c);}
        case del  -> {s.append(         c);}
        case add  -> {s.append(n+" + " +c);}
        case sub  -> {s.append(n+" - " +c);}
        case mul  -> {s.append(n+" * " +c);}
        case div  -> {s.append(n+" / " +c);}
        case mod  -> {s.append(n+" % " +c);}
        case add2 -> {s.append(n+" + " +c+"*2");}
        case down -> {s.append(n+" >> "+c);}
        case up   -> {s.append(n+" << "+c);}
        case min  -> {s.append(n+" < " +c+" ? "+n+" : "+c);}
        case max  -> {s.append(n+" > " +c+" ? "+n+" : "+c);}
        default   -> stop("Op not implemented:", Op);
       }
      return vExecuteAndTrace(""+s);
     }

    String ev (Ops Op, Int I)                                                                                           // Execute a monadic integer operation on a variable
     {final String        n = in0v(), i = I.in1v();                                                                     // Memory fields for target and source integers
      final StringBuilder s = new StringBuilder();
      switch (Op)
       {case set  -> {s.append(         i);}
        case add  -> {s.append(n+" + " +i);}
        case sub  -> {s.append(n+" - " +i);}
        case mul  -> {s.append(n+" * " +i);}
        case div  -> {s.append(n+" / " +i);}
        case mod  -> {s.append(n+" % " +i);}
        case add2 -> {s.append(n+" + " +i+"*2");}
        case down -> {s.append(n+" >> "+i);}
        case up   -> {s.append(n+" << "+i);}
        case min  -> {s.append(n+" < " +i+" ? "+n+" : "+i);}
        case max  -> {s.append(n+" > " +i+" ? "+n+" : "+i);}
        default   -> stop("Op not implemented:", Op);
       }
      return vExecuteAndTrace(""+s);
     }

    final String atf = "%8d assign writeInt = %8d";                                                                     // Trace format for an assign statement

    String vExecuteAndTrace (String Value)                                                                              // Execute and trace an integer operation in Verilog
     {final String        t = onv();
      final String        s = pV(Value+";");
      final String        v = vTrace(  atf, "pc",         Value);
      final StringBuilder a = new StringBuilder();
      a.append(t + " <= " + s);                                                                                         // Update target
      if (!fast) a.append(" "+intMemory().writeIntEnable() + " <= 1; /*WWWW*/");                                        // Start write if necessary
      a.append(v);                                                                                                      // Trace
      return ""+a;
     }
    void jtrace ()    {jTrace(f(atf,  currentPc(), lui(fast ? i() : intMemory().writeInt)));}                           // Trace the integer operation in Java

    Int  Add (int I) {return dup().add(I) ;}                                                                            // Duplicate the target so that a copy is modified rather than the original integer
    Int  Add (Int I) {return dup().add(I) ;}
    Int Add2 (Int I) {return dup().add2(I);}
    Int  Sub (int I) {return dup().sub(I) ;}
    Int  Sub (Int I) {return dup().sub(I) ;}
    Int  Mul (int I) {return dup().mul(I) ;}
    Int  Mul (Int I) {return dup().mul(I) ;}
    Int  Div (int I) {return dup().div(I) ;}
    Int  Div (Int I) {return dup().div(I) ;}
    Int  Mod (int I) {return dup().mod(I) ;}
    Int  Mod (Int I) {return dup().mod(I) ;}
    Int  Inc ()      {return dup().add(1) ;}
    Int  Dec ()      {return dup().sub(1) ;}
    Int   Up ()      {return dup().up()   ;}
    Int   Up (int I) {return dup().up(I)  ;}
    Int   Up (Int I) {return dup().up(I)  ;}
    Int Down ()      {return dup().down() ;}
    Int Down (int I) {return dup().down(I);}
    Int Down (Int I) {return dup().down(I);}
    Int Sqrt ()      {return dup().sqrt() ;}
    Int  Neg ()      {return dup().neg()  ;}
    Int  Abs ()      {return dup().abs()  ;}
    Int  Max (int I) {return dup().max(I) ;}
    Int  Max (Int I) {return dup().max(I) ;}
    Int  Min (int I) {return dup().min(I) ;}
    Int  Min (Int I) {return dup().min(I) ;}

    Bit   eq (int I) {return bie(Ops.eq, I);}                                                                           // Comparisons with an integer constant
    Bit   ne (int I) {return bie(Ops.ne, I);}
    Bit   le (int I) {return bie(Ops.le, I);}
    Bit   lt (int I) {return bie(Ops.lt, I);}
    Bit   ge (int I) {return bie(Ops.ge, I);}
    Bit   gt (int I) {return bie(Ops.gt, I);}

    Bit   eq (Int I) {return bie(Ops.eq, I);}                                                                           // Comparisons with an integer variable
    Bit   ne (Int I) {return bie(Ops.ne, I);}
    Bit   le (Int I) {return bie(Ops.le, I);}
    Bit   lt (Int I) {return bie(Ops.lt, I);}
    Bit   ge (Int I) {return bie(Ops.ge, I);}
    Bit   gt (Int I) {return bie(Ops.gt, I);}

    Bit   ez ()      {return bie(Ops.ez);}
    Bit   nz ()      {return bie(Ops.nz);}

    Bit bie (Ops Op)                                                                                                    // Instruction to perform a boolean comparison between an integer variable and a known constant
     {final Bit b = new Bit();
      S(); b.T();
      new I()
       {void   a() {       bex(Op, b);}
        String v() {return bev(Op, b);}
       }.c(this);                                                                                                       // Target might be a fast integer register
      b.W();
      return b;
     }

    Bit bie (Ops Op, int I)                                                                                             // Instruction to perform a boolean comparison between an integer variable and an integer constant
     {if (fast) stop("Source cannot be a fast integer");
      final Bit b = new Bit();
      S(); b.T();
      new I()
       {void   a() {       bex(Op, b, I);}
        String v() {return bev(Op, b, I);}
       }.c(I);
      b.W();
      return b;
     }

    Bit bie (Ops Op, Int I)                                                                                             // Instruction to perform a boolean comparison between two integer variables
     {if (fast && I.fast) stop("Only one fast integer allowed, Cannot process two fast integers in this operation");    // There is only one variable component per instruction which can be used to hold the index of the target or the source  but not both. Variables have to be indexed else place and route becomes impossible.  Fast integer registers have to be few in number to avoid the same problem.
      final Bit b = new Bit();
      S(); I.S2(); b.T();
      new I()
       {void   a() {I.x(); bex(Op, b, I);}
        String v() {return bev(Op, b, I);}
       }.c(this).c(I);                                                                                                  // Source might be a fast integer register
      b.W();
      return b;
     }

    void bex (Ops Op, Bit B)                                                                                            // Boolean comparison between an integer variable and a known constant
     {x();
      B.v = true;
      B.areas |= areas;                                                                                                 // The target might now be dependent on memory used to create the source value
      switch(Op)
       {case ez -> B.targetBit(sourceInt() == 0);
        case nz -> B.targetBit(sourceInt() != 0);
        default -> stop("Op not implemented:", Op);
       }
      B.jtrace(""+Op);
     }

    void bex (Ops Op, Bit B, int I)                                                                                     // Boolean comparison between an integer variable and an integer constant
     {x();
      B.v = true;
      B.areas |= areas;                                                                                                 // The target might now be dependent on memory used to create the source value
      switch(Op)
       {case eq -> B.targetBit(sourceInt() == I);
        case ne -> B.targetBit(sourceInt() != I);
        case le -> B.targetBit(sourceInt() <= I);
        case lt -> B.targetBit(sourceInt() <  I);
        case ge -> B.targetBit(sourceInt() >= I);
        case gt -> B.targetBit(sourceInt() >  I);
        default -> stop("Op not implemented:", Op);
       }
      B.jtrace(""+Op);
     }

    void bex (Ops Op, Bit B, Int I) {I.x(); B.areas |= areas | I.areas; bex(Op, B, I.i());}                             // Boolean comparison between two integer variables

    String bev (Ops Op, Bit B)                                                                                          // Boolean comparison between an integer and a known constant
     {final StringBuilder s = new StringBuilder();
      final String a = in1v();
      switch(Op)
       {case ez -> s.append("("+a + " == 0) ? 1 : 0");
        case nz -> s.append("("+a + " != 0) ? 1 : 0");
        default -> stop("Op not implemented:", Op);
       }
      return B.vtrace(""+Op, s);
     }

    String bev (Ops Op, Bit B, Int I)                                                                                   // Boolean comparison between two integers
     {final StringBuilder s = new StringBuilder();
      final String a = in1v(), b = I.in2v();
      switch(Op)
       {case eq -> s.append("("+a + " == " + b+") ? 1 : 0");
        case ne -> s.append("("+a + " != " + b+") ? 1 : 0");
        case le -> s.append("("+a + " <= " + b+") ? 1 : 0");
        case lt -> s.append("("+a + " <  " + b+") ? 1 : 0");
        case ge -> s.append("("+a + " >= " + b+") ? 1 : 0");
        case gt -> s.append("("+a + " >  " + b+") ? 1 : 0");
        default -> stop("Op not implemented:", Op);
       }
      return B.vtrace(""+Op, s);
     }

    String bev (Ops Op, Bit B, int I)                                                                                   // Boolean comparison between two integers
     {final StringBuilder s = new StringBuilder();
      final String a = intMemory().read1Int(), b = pV(cawci);
      switch(Op)
       {case eq -> s.append("("+a + " == " + b+") ? 1 : 0");
        case ne -> s.append("("+a + " != " + b+") ? 1 : 0");
        case le -> s.append("("+a + " <= " + b+") ? 1 : 0");
        case lt -> s.append("("+a + " <  " + b+") ? 1 : 0");
        case ge -> s.append("("+a + " >= " + b+") ? 1 : 0");
        case gt -> s.append("("+a + " >  " + b+") ? 1 : 0");
        default -> stop("Op not implemented:", Op);
       }
      return B.vtrace(""+Op, s);
     }

    Int dup () {dup++; return new Int(this);}                                                                           // Duplicate an integer so that the duplicated version can be modified without modifying the original

    void setValid () {v = true;}                                                                                        // Mark an integer as valid

    Bit valid ()                                                                                                        // Whether the integer is valid - these checks are not made in Verilog because it is assumed that of the memory traces match then the behavior of the Verilog is identical to that of the Java and thus there is no need to test the validity of the integers
     {final Bit b = new Bit(); b.nd = true;                                                                             // Do not dump this boolean variable because it holds a value that has no analog in the Verilog code
      new I() {void a() {b.i = v;  b.v = true;} int traces() {return 0;}};
      return b;
     }

    Bit notValid ()                                                                                                     // Whether the integer is invalid - these checks are not made in Verilog because it is assumed that of the memory traces match then the behavior of the Verilog is identical to that of the Java and thus there is no need to test the validity of the integers
     {final Bit b = new Bit(); b.nd = true;                                                                             // Do not dump this boolean variable because it holds a value that has no analog in the Verilog code
      new I() {void a() {b.i = !v; b.v = true;} int traces() {return 0;}};
      return b;
     }

    public String toString ()                                                                                           // Print the integer
     {final String N = name == null ?  "unnamed" : name;
      final String V = v            ? ""+i       : "not set";
      final String C = constant     ? "Constant" : "";
      final String m = C+"Int: "+N+"("+id+") = "+V;
      return !clientServerMode ? m : m+", mode: "+remoteExecutionMode()+", area: "+remoteExecutionArea();
     }

    Int ok (int Value)                                                                                                  // Check the integer. There is no corresponding check in Verilog other than the execution logs matching so there will be an empty instruction generated in the Verilog to "regulate the service"
     {final Int got = this;
      new Itest()
       {void a()
         {if (!got.v) stop("Invalid Int being tested at:", executing().instructionLocation());
          Test.ok(i(), Value);
         }
        String v() {return "/* Int ok(int) */";}
       };
      return this;
     }

    Int ok (Int Value)                                                                                                  // Test an Integer. The value expected and the value got must be valid during the Java execution because the Verilog execution deliberately removes this information on the basis that the Java code is definitive and so if the Verilog trace matches the Java trace the Verilog code is working correctly. The purpose of the validity bit is to internally track whether the integer was ever set during program execution, it is not to convey application information. If an integer with an attached validity bit is required in application logic then Bint should be used.  This feature does not exist in the Verilog code and so there will be an empty instruction generated in the Verilog to "regulate the service"
     {final Int got = this;
      if (immediate() && !Value.v) stop("Invalid expected Int has been supplied for testing");
      new Itest()
       {void    a    ()
         {if (!got.v) stopIn("Invalid int id:", got.id, "name: '"+got.name+"' being tested. Defined at:", got.traceBack);
          Test.ok(got.i(), Value.i());
         }
        String v() {return "/* Int ok(Int) */";}
       };
      return this;
     }

    boolean nio () {return !in && !out;}                                                                                // Not an input wire or an output register

    void intFromMemoryLastUsedHere() {new VarFromMemoryLastUsedHere() {long areas() {return areas;}};}                  // Record the last location at which a variable used data obtained from a memory area
   } // Int                                                                                                             // Int

  class FastInt extends Int {FastInt (String Name) {super(Name, true);}}                                                // Create a fast integer.  A fast integer is held in a Verilog register rather than a separate memory

  abstract class VarFromMemoryLastUsedHere                                                                              // Record where in the code a variable dependent on a memory area was last used
   {VarFromMemoryLastUsedHere()                                                                                         // Record the last location at which a variable used data obtained from a memory area
     {final long areas = areas();
      if (areas == 0) return;                                                                                           // Nothing to do if the variable does not contain data
      final I x = executing();

      for(int i = 0; i < Long.SIZE; ++i)                                                                                // We only check the first few areas because it is quick and easy to do so  where-as checking all areas would be slower and more complex without yielding many more hints as to where it might be possible to release locks early to increase parallelism
       {if (getBit(areas, i))                                                                                           // Was the specified area involved in producing data for this variable
         {final Memory.Locks.Lock l = lockDetails(i);                                                                   // Details of lock
          if (l.active)                                                                                                 // Is the lock active
           {l.lastUsedSteps = steps();                                                                                  // Execution step
            if (x != null) l.lastUsedInstructionNumber = x.instructionNumber;                                           // Corresponding instruction number if available
            if (x != null) l.lastUsedTraceBack         = x.traceBack;                                                   // Traceback from instruction at which data from this memory area was last used
           }
         }
       }
     }
    abstract long areas();                                                                                              // Return a long integer that indicates the memory areas that a variable is dependent on
   }

//D2 Boolean Integer                                                                                                    // An integer that can be specifically valid or invalid thus requiring an extra validity bit only for specified integers rather than all integers in the Verilog representationOperations on integer values

  final class Bint implements Computable                                                                                // An integer that can be specified as valid or invalid
   {final Bit b = new Bit("Bint.b").clear();                                                                            // Whether the associated integer is valid or invalid
    final Int i = new Int("Bint.i");                                                                                    // The integer component
    Bint set (Int I) {b.set(); i.set(I); return this;}                                                                  // Set to a known value
    Bit    b ()      {i.bint++;          return b;   }                                                                  // Return boolean component
    int   ii ()      {                   return i().i();}                                                               // Return integer value if available
    Int    i ()
     {if (immediate() && !b.b()) stop("Requested int component from unset Bint");                                       // Complain if there is no integer component to return
      return i;
     }

    Bit       valid ()      {i.bint++;            return b;       }                                                     // Whether the boolean integer is valid
    Bit    notValid ()      {i.bint++;            return b.Flip();}                                                     // Whether the boolean integer is invalid
    Bint invalidate ()      {i.bint++; b.clear(); return this;    }                                                     // Mark the integer as invalid after all

    Bint () {}                                                                                                          // Constructors
    Bint (String Name) {i.name = b.name = Name;}

    Bint copy (Bint Source)                                                                                             // Copy a boolean integer
     {new If (Source.b)
       {void Then() {b.set(); i.set(Source.i());}                                                                       // Set target as valid to match source and copy the source integer
        void Else() {i.bint++; b.clear();};                                                                             // Set target as invalid to match source
       };
      return this;
     }

    Bint dup ()                                                                                                         // Duplicate a bit integer preserving its state
     {final Bint d = new Bint(i.name);
      d.b.set(b());
      new If (this) {void Then() {d.i.set(i());}};                                                                      // Set the integer value if if the bit integer is valid
      return d;
     }

    Bint ok (boolean Value) {new I() {void a() {Test.ok(b.b(), Value);} boolean trace() {return false;}}; return this;} // Test the boolean value of the boolean integer
    Bint ok (int     Value) {new I() {void a() {Test.ok(i.i(), Value);} boolean trace() {return false;}}; return this;} // Test the integer value of the boolean integer
    Bint ok (Int Value) {new I() {void a() {Test.ok(i.i(), Value.i());} boolean trace() {return false;}}; return this;} // Test the integer value of the boolean integer

    public String toString ()                                                                                           // Print the boolean integer
     {final String N = i.name == null ?  "unnamed" : i.name;
      final String V = b.v            ? ""+ii()    : "not set";
      final String m = "Bint: "+N+"("+i.id+") = "+V + "    int: "+i+"  bit: "+b;
      return !clientServerMode ? m : m+", mode: "+remoteExecutionMode()+", area: "+remoteExecutionArea();
     }
   } // Bint

//D2 Do nothing                                                                                                         // But do it very well

  I nop ()                                                                                                              // Do nothing
   {return new I()
     {void   a() {                     jTrace(f("%8d NOP", currentPc()));}
      String v() {return "/* NOP */" + vTrace(  "%8d NOP", "pc"        );}
     };
   }

  <T> I push (Stack<T> S, Supplier<T> T)                                                                                // Push something onto a stack of somethings inside an instruction
   {return new I()
     {void        a() {S.push(T.get());}
      boolean trace() {return false;}
     };
   }

//D1 Memory                                                                                                             // Operations on memory divided into units

  class Memory                                                                                                          // Memory made of units
   {final String                 name;                                                                                  // Optional name for the memory
    final int                      id;                                                                                  // Unique identifier for this memory
    final Locks                 locks;                                                                                  // Locks held over areas of memory
    final AddressToArea addressToArea;                                                                                  // Lambda to translate address to areas that can be locked
    final String           memoryFile;                                                                                  // Load memory from this file if specified
    boolean                  readOnly;                                                                                  // Read only memory if true
    int []                      units;                                                                                  // Bytes of main memory
    int                       read0Int = 0;                                                                             // Integer read from memory via first  virtual read port
    int                       read1Int = 0;                                                                             // Integer read from memory via second virtual read port
    int                       read2Int = 0;                                                                             // Integer read from memory via third  virtual read port
    int                       writeInt = 0;                                                                             // Integer to write into memory
    int                 readWriteIndex = 0;                                                                             // Index at which to read an integer via first  virtual read port and also the index with which to write into memory
    boolean             writeIntEnable = false;                                                                         // Enable write for an integer

    void reallocate (final int Size) {units = new int[Size];}                                                           // Resize the memory

    static int bitsPerUnit () {return Integer.SIZE;}                                                                    // Bits per memory unit

    Memory (int Length, String Name, Writability Writability, AddressToArea AddressToArea, String MemoryFile)           // Create and clear some memory
     {name = Name; readOnly = Writability.readOnly(); addressToArea = AddressToArea; memoryFile = MemoryFile;
      locks = new Locks();                                                                                              // Locks for this memory
      units = new int[Length];
      for(int i = 0; i < Length; ++i) units[i] = 0;                                                                     // Clear memory. In Verilog this is done using readmemh in an initial block. For a real chip perhaps an instruction to do this?
      final Stack<Memory> m = memories(); id = m.size(); m.push(this);                                                  // Give the memory a unique identifier and save it in the main program
      if (memoryFile != null) loadMemory(memoryFile);
     }

    static abstract class          Writability {boolean readWrite() {return false;} boolean readOnly() {return true ;}} // Read, write status of memory
    static class ReadOnly  extends Writability {boolean readWrite() {return false;} boolean readOnly() {return true ;}} // Read, only memory
    static class ReadWrite extends Writability {boolean readWrite() {return true ;} boolean readOnly() {return false;}} // Read, write memory

    int              size ()         {return units.length;}                                                             // Size of memory
    String              i ()         {return ""+id;}                                                                    // Number of memory a string for use in writing Verilog
    String              n ()         {return this == intMemory() ? "ints" : this == bitMemory() ? "bits" : "m_"+id;}    // Name of memory
    String              m ()         {return "memory_"+n();}                                                            // Name of memory module used to externalize memory for Yosys
    String              n (String I) {return n() + "["+I+"]";}                                                          // Name of indexed memory
    String              n (String I, String J) {return n() + "["+I+"]["+J+"]";}                                         // Name of indexed memory
    String           name ()         {return name == null ? "" :     name;}                                             // Name of the Verilog routine to dump this memory in decimal
    String         nameSp ()         {return name == null ? "" : " "+name;}                                             // Simplifies code that would otherwise leave a trailing blank when a name was not supplied by the caller

    void               im (Int I)    {pcConstant(compiling(), I.id);}                                                   // Save the integer variable used for this memory access at this instruction
    void               im (Bit B)    {pcConstant(compiling(), B.id);}                                                   // Save the boolean variable used for this memory access at this instruction

    String            wdi ()         {return writeIntEnable() + " <= 0; ";}                                             // Write disable integer
    String            wei ()         {return writeIntEnable() + " <= 1; ";}                                             // Write enable integer

    String       read0Int ()         {return n() + "_read0Int      ";}                                                  // Integer read from memory via first  virtual port
    String       read1Int ()         {return n() + "_read1Int      ";}                                                  // Integer read from memory via second virtual port
    String       read2Int ()         {return n() + "_read2Int      ";}                                                  // Integer read from memory via third  virtual port
    String readWriteIndex ()         {return n() + "_readWriteIndex";}                                                  // Index at which to read integer via first  virtual memory port
    String       writeInt ()         {return n() + "_writeInt      ";}                                                  // Integer to write into memory
    String writeIntEnable ()         {return n() + "_writeIntEnable";}                                                  // Write enable flag
    String         memory (int I)    {return n() + ".memory["+I+"]" ;}                                                  // Memory reference

    String dumpVerilogMemoryInDecimalName () {return "dumpDecimal_"+id;}                                                // Name of the Verilog routine to dump this memory in decimal

    Memory copy (Memory SourceMemory, Int SourceOffset, Int TargetOffset, int Width)                                    // Copy from the specified memory into the current one. Example: copy one left into another during split
     {if (readOnly) stop("Target memory is read only and so cannot be copied into");
      final Memory S = SourceMemory;                                                                                    // Source memory
      final Int    v = new Int("value of memory");                                                                      // Value being transferred between memories
      new ForCount(Width)                                                                                               // Copy the specified number of bytes from the source memory to the target memory
       {void body(Int Index)
         {final Int s = SourceOffset.Add(Index);                                                                        // Source address
          final Int t = TargetOffset.Add(Index);                                                                        // Target address

          new RemoteExecution(new Int(addressToArea.addressToArea(s)), computables(s), v)                               // Get value from source memory
           {void remoteExecutionBody()
             {v.set(SourceMemory.getInt(s));
             }
           };
          new RemoteExecution(new Int(addressToArea.addressToArea(t)), computables(t, v))
           {void remoteExecutionBody()
             {putInt(t, v);                                                                                             // Put value into target memory
             }
           };
         }
       };
      return this;
     }

    Memory clear ()                                                                                                     // Clear memory in Java. Example: clear the merge path in Tree
     {if (readOnly) stop("Target memory is read only and so cannot be cleared");
      new ForCount (size()) {void  body(Int Index) {putInt(Index, Zero);}};
      return this;
     }

    Memory clear (Int Start, int Width)                                                                                 // Clear memory range in Java
     {if (readOnly) stop("Target memory is read only and so cannot be cleared even in part");
      new ForCount (Start, Start.Add(Width)) {void body(Int Index) {putInt(Index, Zero);}};
      return this;
     }

    Int getInt (Int I)                                                                                                  // Retrieve the indicated integer from this memory using its first read port
     {final Int       r = new Int();                                                                                    // Location at which the retrieved integer will be stored in the integer memory
      final Memory ints = intMemory();                                                                                  // Integer memory
      final boolean   x = !immediate();                                                                                 // The integer and bit memories are not created during immediate execution
      lockMemory(I);                                                                                                    // Lock the memory to be accessed and retain the lock until explicitly freed

      I.T();                                                                                                            // Retrieve value of the indexing integer from the memory that holds integers so it can be used to index this memory

      new I()                                                                                                           // Set the target index to read from this memory
       {void   a() {       readWriteIndex        =     I.in0j();     jTrace(f("%8d getInt1 Get index %8d",  currentPc(), lui(I.in0j())));}
        String v() {return readWriteIndex() + " <= " + I.in0v()+"; "+vTrace(  "%8d getInt1 Get index %8d", "pc",             I.in0v());}
       }.c(I);

      new I()                                                                                                           // Prepare to write the result read from this memory back into the memory used to hold integers
       {void   a() {       ints.readWriteIndex        =  r.id;        jTrace(f("%8d getInt2 Set write index %8d",  currentPc(), r.id));}
        String v() {return ints.readWriteIndex() + " <= "+cawci+";" + vTrace(  "%8d getInt2 Set write index %8d", "pc",        cawci);}
       }.c(r.id);

      new I()                                                                                                           // Write integer obtained from this memory back into the memory that holds integers and start the write to memory process.  If we had used the "W" method we would have to use another clock cycle.  Perhaps another table that tells us whether to assert or clear write enable for each memory would be helpful in automating this action and running it in parallel with other instructions
       {void   a() {read0Int = r.i(units[I.i]); r.v = true; ints.writeInt        =     read0Int;       ints.writeIntEnable        = true; jTrace(f("%8d getInt3 save %8d = %8d",  currentPc(), ints.readWriteIndex, lui(read0Int)));}
        String v() {return                                  ints.writeInt() + " <= " + read0Int()+"; "+ints.writeIntEnable() + " <= 1;" + vTrace(  "%8d getInt3 save %8d = %8d", "pc",         ints.readWriteIndex(),   read0Int());}
       };

      new I()                                                                                                           // Complete write.
       {void   a() {
         if (x && ints.units[r.id] == r.i()) wastedReads.inc(traceBack);
         if (x) ints.units[r.id] = r.i(); ints.writeIntEnable        = false; jTrace(f("%8d getInt4 disable write",  currentPc()));}
        String v() {return                ints.writeIntEnable() + " <= 0;" +  vTrace(  "%8d getInt4 disable write", "pc"         );}
       };
      return r;
     }

    Bit getBit (Int I, Int J)                                                                                           // Get the indicated bit in indicated memory location in this memory and store it into the bit memory
     {if (I.fast && J.fast) stop("Index and bit index must not both be fast integer registers");
      final Bit       r = new Bit();                                                                                    // Location at which the bit will be stored in the bit memory
      final Memory ints = intMemory();                                                                                  // Integer memory
      final Memory bits = bitMemory();                                                                                  // Integer memory
      final boolean   x = !immediate();                                                                                 // The integer and bit memories are not created during immediate execution
      lockMemory(I);                                                                                                    // Lock the memory to be accessed and retain the lock until explicitly freed

      J.S(); I.T();                                                                                                     // Retrieve value of the indexing integers from the memory that holds integers so it can be used to index this memory for the desired bit.  Obviously at some point these instructions should be executed in parallel as we have enough read ports to do so

      new I()                                                                                                           // Set the target index to read from this memory
       {void   a() {       readWriteIndex      =   I.in0j();     jTrace(f("%8d getBit1 Get index %8d.%8d",  currentPc(), ints.read0Int, lui(I.in0j())));}
        String v() {return readWriteIndex()+" <= "+I.in0v()+"; "+vTrace(  "%8d getBit1 Get index %8d.%8d", "pc",         ints.read0Int(),   I.in0v());}
       }.c(I);

      new I()                                                                                                           // Prepare to write the result read from this memory back into the memory used to hold bits
       {void   a() {       bits.readWriteIndex      =  r.id;      jTrace(f("%8d getBit2 Set write index %8d",  currentPc(), r.id));}
        String v() {return bits.readWriteIndex()+" <= "+cawci+";"+vTrace(  "%8d getBit2 Set write index %8d", "pc",        cawci);}
       }.c(r.id);

      new I()                                                                                                           // Write bit obtained from this memory back into the memory that holds bits
       {void   a() {read0Int = (r.i = Test.getBit(units[I.i()], J.i())) ? 1 : 0; r.v = true;
                           bits.writeInt        =     read0Int;                             bits.writeIntEnable        = true; jTrace(f("%8d getBit3 save %8d = %8d",  currentPc(), bits.readWriteIndex, lui(read0Int)));}
        String v() {return bits.writeInt() + " <= " + read0Int()+"["+J.in1v()+"] ? 1 : 0; "+bits.writeIntEnable() + " <= 1;" + vTrace(  "%8d getBit3 save %8d = %8d", "pc",         bits.readWriteIndex(),   read0Int()+"["+J.in1v()+"]");}
       }.c(I).c(J);

      new I()                                                                                                           // Complete write
       {void   a() {if (x) bits.units[r.id] = r.i ? 1 : 0; bits.writeIntEnable        = false; jTrace(f("%8d getBit4 disable write",  currentPc()));}
        String v() {return                                 bits.writeIntEnable() + " <= 0;" +  vTrace(  "%8d getBit4 disable write", "pc"         );}
       };
      return r;
     }

    Bit getBit (Int I) {return getBit(I.Div(Integer.SIZE), I.Mod(Integer.SIZE));}                                       // Get the bit at the bit indexed location using the first memory port

    Memory putInt (Int Index, Int Value)                                                                                // Write to the indexed memory location the value of the specified source integer
     {final Int I = Index, J = Value;                                                                                   // Load the index and the value
      final Memory ints = intMemory();
      if (readOnly) stop("Target memory is read only and so cannot have an integer written into it");
      lockMemory(I);                                                                                                    // Lock the memory to be accessed and retain the lock until explicitly freed

      I.S(); J.S2();                                                                                                    // Load integer values from the integers memory.

      new I()                                                                                                           // Set target index of memory to be written while waiting for last read to complete
       {void   a() {        readWriteIndex       =     I.in1j();     jTrace(f("%8d putInt2 Index %8d",  currentPc(), lui(I.in1j())));}
        String v() {return readWriteIndex() + " <= " + I.in1v()+"; "+vTrace(  "%8d putInt2 Index %8d", "pc",             I.in1v());}
       }.c(I);

      new I()                                                                                                           // Integer to write
       {void   a() {        writeInt       =     J.in2j();     writeIntEnable        = true; jTrace(f("%8d putInt3 Value %8d",  currentPc(), lui(J.in2j())));}
        String v() {return writeInt() + " <= " + J.in2v()+"; "+writeIntEnable() + " <= 1;" + vTrace(  "%8d putInt3 Value %8d", "pc",             J.in2v());}
       }.c(J);

      new I()                                                                                                           // Finish write
       {void   a() {if (units[I.i] == J.i()) wastedWrites.inc(traceBack);
                    units[I.i] = J.i(); writeIntEnable        = false; jTrace(f("%8d putInt4 Finish",  currentPc()));}
        String v() {return              writeIntEnable() + " <= 0;" +  vTrace(  "%8d putInt4 Finish", "pc"         );}
       };
      return this;
     }

    Memory putBit (Int Index, Int Bit, Bit Value)                                                                       // Set the bit at the indicated position at the indexed location in this memory to the specified value
     {final Int I = Index, J = Bit; final Bit K = Value;
      final Memory bits = bitMemory();
      final Memory ints = intMemory();
      if (readOnly) stop("Target memory is read only and so cannot have a bit written into it");
      lockMemory(I);                                                                                                    // Lock the memory to be accessed and retain the lock until explicitly freed

      final Int i = getInt(I);                                                                                          // Get the underlying integer whose bit is going to be updated

      K.S(); I.S(); J.S2(); i.T();                                                                                      // Retrieve the value of the bit from the bit memory and the values of the integers from the integer memory.

      new I()                                                                                                           // Set target index of integer in memory containing the bit so it gets read
       {void   a() {       readWriteIndex        =     I.in1j();      jTrace(f("%8d putBit1 i=%8d I=%8d",  currentPc(), lui(i.in0j()),  lui(I.in1j())));}
        String v() {return readWriteIndex() + " <= " + I.in1v()+"; "+ vTrace(  "%8d putBit1 i=%8d I=%8d", "pc",             i.in0v(),       I.in1v());}
       }.c(I);

      new I()                                                                                                           // Integer to update as read from memory
       {void   a() {       writeInt      =     read0Int;      jTrace(f("%8d putBit2 %8d",  currentPc(),  lui(read0Int)));}
        String v() {return writeInt()+" <= " + read0Int()+";"+vTrace(  "%8d putBit2 %8d", "pc",              read0Int());}
       };

      new I()                                                                                                           // Integer to write with bit replaced and wrote enabled
       {void   a() {writeInt = setBit(writeInt, J.in2j(),               bits.read1Int != 0);    writeIntEnable        = true; jTrace(f("%8d putBit3 i=%8d J=%8d K=%8d rwi=%8d",  currentPc(),  lui(i.in0j()),  lui(J.in2j()), lui(bits.read1Int), lui(readWriteIndex)));}
        String v() {return writeInt()+"["+      J.in2v()+"]" + " <= " + bits.read1Int()+"[0]; "+writeIntEnable() + " <= 1;" + vTrace(  "%8d putBit3 i=%8d J=%8d K=%8d rwi=%8d", "pc",              i.in0v(),       J.in2v(),      bits.read1Int(),    readWriteIndex());}
       }.c(J);

      new I()                                                                                                           // Finish write
       {void   a() {if (units[I.i()] == setBit(units[I.i()], J.i(), K.i)) wastedWrites.inc(traceBack);
                        units[I.i()] =  setBit(units[I.i()], J.i(), K.i);
                            writeIntEnable      = false; jTrace(f("%8d putBit4 i=%8d K=%8d wi=%8d,%8d",  currentPc(), lui(i.in0j()), lui(bits.read1Int),  lui(units[I.i()]), lui(writeInt)));}
        String v() {return  writeIntEnable()+" <= 0;" +  vTrace(  "%8d putBit4 i=%8d K=%8d wi=%8d,%8d", "pc",             i.in0v(),      bits.read1Int(),     writeInt(),        writeInt());}
       };

      return this;
     }

    Memory putBit (Int I, Bit K) {putBit(I.Div(Integer.SIZE), I.Mod(Integer.SIZE), K); return this;}                    // Set the bit at the bit indexed position

//D2 Memory references                                                                                                  // References to byte memory

    final class Ref implements Computable                                                                               // Reference into memory from a variable base
     {final Int         base;                                                                                           // Base for data structure in memory
      final int       offset;                                                                                           // Offset from base
      final Int      address = new Int("memory address");                                                               // Resulting address
      final boolean zeroBase;                                                                                           // Whether this memory reference is zero based or not
      final Memory         m = Memory.this;
      final String traceBack = traceBack();

      Ref ()                    {base = Zero;                   offset = 0;          zeroBase = true;}                  // Create a new constant zero base memory reference
      Ref (boolean ZeroBase)    {base = new Int("base").set(0); offset = 0;          zeroBase = ZeroBase;}              // Create a new variably based memory reference
      Ref (Ref Ref, int Offset) {base = Ref.base;  offset = Ref.offset + Offset;     zeroBase = Ref.zeroBase;}          // Create a new memory reference relative to an existing memory reference
      Ref (Ref Ref, Int Offset) {base = Ref.base.Add(Offset);   offset = Ref.offset; zeroBase = Ref.zeroBase;}          // Create a new memory reference relative to an existing memory reference

      void      copy (Ref Source, int Width){m.copy(Source.m, Source.address(), address(), Width);}                     // Copy the specified memory possibly from this or another memory
      void     clear (int Width)            {m.clear(address(), Width);}                                                // Clear memory by setting its bytes to zero
      Int     getInt (Int I)                {return m.getInt(address().add(I));}                                        // Get the int at the indicated position
      Bit     getBit (Int I)                {return m.getBit(address().mul(Integer.SIZE).add(I));}                      // Get the bit at the bit indexed location
      Int     getInt ()                     {return m.getInt(address());}                                               // Get the referenced int
      void    putInt (Int J)                {m.putInt(       address(), J);}                                            // Put the referenced int at zero offset in this memory reference
      void    putInt (Int I, Int J)         {m.putInt(       address().add(I), J);}                                     // Set the int at the indicated position relative to the start to the specified value
      void    putBit (Int I, Bit K)         {m.putBit(       address().mul(Integer.SIZE).add(I), K);}                   // Set the bit at the bit indexed position
      Ref       step (int Width)            {return new Ref(this, Width);}                                              // Step up from an existing ref to make a new one
      Ref       step (Int Width)            {return new Ref(this, Width);}                                              // Step up from an existing ref to make a new one
      Int    address ()                     {address.set(offset);  return base == null ? address : address.add(base);}  // Address from base and offset: offset is always present while base is optional.

      int     getInt (int I) {                                        return units[I+base.i()+offset];}                 // Get an integer immediately when debugging
      boolean getBit (int I) {final int i = getInt(I / Integer.SIZE); return Test.getBit(i, I % Integer.SIZE);}         // Get a boolean  immediately when debugging

      Ref setBase(Int Base)                                                                                             // Set the base of a chain of memory references
       {if (zeroBase) stop("Cannot set a new base for a zero based memory reference");                                  // Zero based memory references cannot be relocated
        base.set(Base);
        return this;
       }

      int getStart        () {in(); return base.i()+offset;}                                                            // Get the current location in memory indicated by this reference assuming we are inside an instruction
      Int getCurrentStart () {ai(); return address();}                                                                  // Get the current location in memory indicated by this reference assuming we are outside an instruction

      public String toString () {return "Ref: "+(base != null ? ""+base.i()+"+" : "")+offset;}                          // Print memory reference
     } // Ref

//D2 Dump memory                                                                                                        // Dump or print memory

    public String toString ()                                                                                           // Print memory
     {final StringBuilder s = new StringBuilder();
      s.append("Memory size: "+units.length+":"+size());
      for (int i = 0, N = size(); i < N; i++) s.append(f("%4d %3d\n", i, units[i]));
      return ""+s;
     }

    String dumpJavaMemoryInDecimal ()                                                                                   // Dump java memory in decimal format
     {final int N = 10;
      final StringBuilder s = new StringBuilder();

      s.append(substitute("Memory {i}{n}\n", "i", ""+id, "n", nameSp()));                                               // Title
      s.append("         ");

      for (int i = 0; i < N; i++)                s.append(f("%4d ", i));                                                // Column headers
      s.append("\n");

      for (int i = 0; i < size(); i++)                                                                                  // Memory values
       {if (i % N == 0)                          s.append(f("%08d ", i));

        final long b = lui(units[i]);
        if (b != 0) s.append(f("%4d ", b)); else s.append("     ");
        if ((i + 1) % N == 0)                    s.append("\n");
       }
      if (size() % N != 0)                       s.append("\n");

    //s.append(f("      read0Int = %8d\n", read0Int));                                                                  // Different behavior in Verilog and Java.
      s.append(f("      read1Int = %8d\n", lui(read1Int)));
      s.append(f("      read2Int = %8d\n", lui(read2Int)));
      s.append(f("      writeInt = %8d\n", lui(writeInt)));
      s.append(f("readWriteIndex = %8d\n", readWriteIndex));
      s.append(f("writeIntEnable = %8d\n", writeIntEnable ? 1 : 0));

      return ""+s;
     }

    void dumpMemory (DataOutputStream Out) throws Exception                                                             // Write memory into an output stream
     {Out.writeInt(units.length);
      for (int a : units) Out.writeInt(a);
     }

    void dumpMemory (String File)                                                                                       // Write memory into a file
     {makePath(fpx(File));
      try (DataOutputStream out = new DataOutputStream(Files.newOutputStream(Path.of(File))))
       {dumpMemory(out);
       }
      catch(Exception E) {stop("Unable to write memory into file:", File,  E, traceBack(E));}
     }

    void loadMemory (DataInputStream In) throws Exception                                                               // Load memory from an input stream
     {final int N = In.readInt();
      units = new int[N];
      for (int i = 0; i < N; i++) units[i] = In.readInt();
     }

    void loadMemory (String File)                                                                                       // Load memory from a file if supplied
     {if (File == null) return;
      try (DataInputStream in = new DataInputStream(Files.newInputStream(Path.of(File))))
       {loadMemory(in);
       }
      catch(Exception E) {stop("Unable to read memory from file:", File,  E, traceBack(E));}
     }

    void dumpMemoryInstruction (String File)                                                                            // Dump memory from a file if supplied
     {if (File == null) return;
      new I() {void a() {dumpMemory(File);}  boolean trace() {return false;}};
     }

    void loadMemoryInstruction (String File)                                                                            // Load memory from a file if supplied
     {if (File == null) return;
      new I() {void a() {loadMemory(File);} boolean trace() {return false;}};
     }

//D3 Verilog                                                                                                            // Verilog representation of memory

    String index ()         {return "index_memory_"+id;}                                                                // Integer to index this memory
    String sizeParameter () {return "MEMORY_"+id;}                                                                      // Amount of memory

    String memoryModule ()                                                                                              // Verilog module representing memory
     {final StringBuilder s = readOnly ? new StringBuilder(substitute("""
                                                                                                                        // Read only memory
(* blackbox *) module {name}                                                                                            // Memory module
 (input  wire                clk0,                                                                                      // Clock
  input  wire                 cs0,                                                                                      // Memory selected when high
  input  reg[31:0]          addr0,                                                                                      // Index in memory of integer to be read or written
  output reg[31:0]          dout0);                                                                                     // Integer read from memory
`ifdef __ICARUS__
  reg[31:0] memory [0:{size}-1];                                                                                        // Memory
  reg[31:0] i;                                                                                                          // Index

  always @(posedge clk0) begin                                                                                          // Synchronous memory access
    if (cs0) dout0 <= memory[addr0];                                                                                    // Read an integer from memory
  end
`endif
endmodule
""", "name", m(), "size", ""+size())) : new StringBuilder(substitute("""
                                                                                                                        // Read write memory
(* blackbox *) module {name}                                                                                            // Memory module
 (input  wire                clk0,                                                                                      // Clock for reads
  input  wire                clk1,                                                                                      // Clock for writes
  input  wire                csb0,                                                                                      // Chip select - selects memory for write
  input  wire                csb1,                                                                                      // Chip select - selects memory for read
  input  reg[31:0]          addr0,                                                                                      // Index in memory of integer to be written
  input  reg[31:0]          addr1,                                                                                      // Index in memory of integer to be read
  input  reg[31:0]           din0,                                                                                      // Integer to write into memory
  output reg[31:0]          dout1);                                                                                     // Integer read from memory
`ifdef __ICARUS__
  reg[31:0] memory [0:{size}-1];                                                                                        // Memory
  reg[31:0] i;                                                                                                          // Index

  initial for (i = 0; i < {size}; i = i + 1) memory[i] = 0;                                                             // Clear memory to zeros at start

  always @(posedge clk0) begin                                                                                          // Synchronous memory access
    if (csb0) memory[addr0] <= din0;                                                                                    // Write
    if (csb1) dout1 <= memory[addr1];                                                                                   // Read
  end
`endif
endmodule
""", "name", m(), "size", ""+size()));

      final FileNames f = blackBoxFolder.file(m());                                                                     // Write black box description for memory so that Silicon compiler can incorporate it
      writeFile(f.v$(), ""+s);
      blackBoxes.push(f);

      return "\n`ifndef SYNTHESIS"+s+"`endif\n";                                                                        // During testing the black boxes are included in line and icarus Verilog simulates them directly ignoring the black box flag. When using silicon compiler, the black boxes are put in separate files which are added to the project phase via the appropriate file set.
     }

    String instantiateModule ()                                                                                         // Instantiate a memory module
     {final StringBuilder s = new StringBuilder();
      s.append("\n// Memory module: "+ n() + " " + name() + "\n");                                                      // Memory module title
      s.append("  reg[31:0] "+        read0Int() +";\n");                                                               // First integer read from memory
      s.append("  reg[31:0] "+        read1Int() +"; initial "+       read1Int() + "= 0;\n");                           // Second integer read from memory
      s.append("  reg[31:0] "+        read2Int() +"; initial "+       read2Int() + "= 0;\n");                           // First integer read from memory
      s.append("  reg[31:0] "+  readWriteIndex() +"; initial "+ readWriteIndex() + "= 0;\n");                           // Index at which to read first integer from memory
      if (!readOnly)                                                                                                    // Write port for writable memory
       {s.append("  reg[31:0] "+        writeInt() +"; initial "+       writeInt() + "= 0;\n");                         // Integer to write into memory
        s.append("  reg       "+  writeIntEnable() +"; initial "+ writeIntEnable() + "= 0;\n");                         // Write enable when writing integer data into memory
       }
      s.append("  "+ connectMemoryModule());                                                                            // Connect to memory module
      return ""+s;
     }

    String connectMemoryModule ()                                                                                       // Connect main process to memory module
     {return readOnly ? substitute("""

  {moduleName} {n}                                                                                                      // Memory module {name}
   (.clk0            (clock),                                                                                           // Clock
    .cs0             (1),                                                                                               // Enable memory for read on high
    .addr0           ({n}_readWriteIndex),                                                                              // Read and write address
    .dout0           ({n}_read0Int      ));                                                                             // Integer data read
""", "moduleName", m(), "n", n()) : substitute("""

  {moduleName} {n}                                                                                                      // Memory module {name}
   (.clk0            (clock),                                                                                           // Clock
    .csb0            ( {n}_writeIntEnable),                                                                             // Enable memory for write on high
    .csb1            (!{n}_writeIntEnable),                                                                             // Enable memory for read on high
    .addr0           ( {n}_readWriteIndex),                                                                             // Read address
    .addr1           ( {n}_readWriteIndex),                                                                             // Write address
    .din0            ( {n}_writeInt      ),                                                                             // Integer to write
    .dout1           ( {n}_read0Int      ));                                                                            // Integer data read
""", "moduleName", m(), "n", n());
     }

//D2 Memory Dumps                                                                                                       // Overridable dump memory methods for Java and Verilog

    String dumpVerilog ()             {return dumpVerilogMemoryInDecimalName()+"();";}
    String      memory (String Index) {return substitute("{n}.memory[{i}]", "n", n(), "i", Index);}                     // Verilog to get the indexed location in memory

//D2 OpenRAM                                                                                                            // Generate OpenRAM versions of each memory

    void openRam ()                                                                                                     // Generate OpenRAM modules
     {new Ram(units.length, Integer.SIZE, verilogTestFolder, name);
     }

//D2 Locks                                                                                                              // Each memory can be locked to prevent multiple processes from reading or modifying its contents concurrently. Specifically, when a remote execution request is made, the target memory area is locked. Variables copied to the server controlling that memory area must be defined to avoid complaints. Variables copied back to the client when remote execution completes are marked as having originated in the current memory area. Subsequent operations on these variables propagate and combine this information. When a lock is explicitly released, all variables whose values depend on information from that memory area remaining unchanged are invalidated. This reflects the fact that another process can now modify the memory locations from which those values originated.

    class Locks                                                                                                         // Locks held by the currently executing programs.  Static to avoid tying it to a particular program. Although there is, in effect, only one CPU never the less we can have one program called inside another to provide a simulation of more than one program running at a time with the advantages of determinism and repeatability.
     {final TreeMap<Integer,Lock> locks = new TreeMap<>();                                                              // Index each lock
      int size = 0;                                                                                                     // The number

      class Lock                                                                                                        // A lock on an area of memory. It is up to the user to respect the lock and to know to how much memory it applies
       {final int                area;                                                                                  // The area being locked
        boolean                active;                                                                                  // The lock is active
        String          lockTraceBack;                                                                                  // The location in the code that created the lock
        String          freeTraceBack;                                                                                  // The location in the code that freed the lock
        String      lastUsedTraceBack;                                                                                  // Traceback from instruction at which data from this memory area was last used
        int             lastUsedSteps;                                                                                  // Step at which data from the locked area was last used
        int lastUsedInstructionNumber;                                                                                  // Number of instruction at which data from this area was last used

        Lock (int Area)                                                                                                 // Create a new lock
         {area = Area; active = false; lockTraceBack = traceBack(); locks.put(Area, this);
         }
       } /* Lock */

      int size ()                                                                                                       // Number of locks currently active
       {int c = 0;                                                                                                      // Count of number of locks currently active
        for(Lock l : locks.values()) if (l.active) ++c;                                                                 // Count number of active locks
        return c;
       }

      Lock lockDetails (int Area) {return locks.containsKey(Area) ? locks.get(Area) : new Lock(Area);}                  // Get details of a lock

      boolean getLock (int Area, String TraceBack)                                                                      // Get a lock on an area in memory
       {if (!checkLocks) return false;                                                                                  // Optionally ignore locking to facilitate testing
        final Lock l = lockDetails(Area);                                                                               // Locate lock for area
        l.lockTraceBack = TraceBack;                                                                                    // Record where this lock was obtained
        if (l.active) return false;                                                                                     // Already have lock
        l.active = true; ++size;                                                                                        // Mark the lock as active and increase the total number of active locks
        return true;                                                                                                    // Successfully locked the memory area
       }

      boolean freeLock (int Area, String TraceBack)                                                                     // Free a read lock and indicate if it exists or not.
       {if (!checkLocks) return false;                                                                                  // Optionally ignore locking to facilitate testing
        final Lock l = lockDetails(Area);                                                                               // Locate lock for area
        if (!l.active) return false;                                                                                    // The lock is already free
        l.active = false; --size;                                                                                       // Remove lock and reduce total number of active locks
        l.freeTraceBack = TraceBack;
        return true;                                                                                                    // The lock was successfully removed
       }

      public String printLocks (boolean TraceBack)                                                                      // Dump locks with optional trace back details
       {if (size == 0)  return "No locks held\n";
        final StringBuilder s = new StringBuilder();
        s.append(f("Locks, size: %d\n", size));
        s.append(f("%5s  %5s  %5s  %5s\n", "#", "Area", "Step", "Instruction"));                                        // Titles
        int i = 0;                                                                                                      // Sequence number
        for(Integer L: locks.keySet())                                                                                  // Each lock
         {final Lock l = lockDetails(L);                                                                                // Details of lock
          if (l.active)                                                                                                 // Each active lock
           {s.append(f("%5d  %5d", ++i, L));                                                                            // Area still locked
            if (l.lastUsedTraceBack != null) s.append(f("  %5d  %5d", l.lastUsedSteps, l.lastUsedInstructionNumber));   // Execution sequence of the instruction which modified the last used variable accessing that area if any
            s.append("\n");
            if (l.lockTraceBack     != null) s.append(f("\nLock %d obtained at:\n%s\n", l.area, l.lockTraceBack));      // Location of the instruction which obtained the lock
            if (l.freeTraceBack     != null) s.append(f("\nLock %d freed at:\n%s\n",    l.area, l.freeTraceBack));      // Location of the instruction which obtained the lock
            if (l.lastUsedTraceBack != null) s.append(f("\nArea %d last referenced at:\n%s\n",  l.lastUsedTraceBack));  // Location of the instruction which modified the last used variable - this gives an indication of the earliest point at which the memory area can be unlocked
           }
         }
        return ""+s;
       }

      public String  dumpLocks () {return ""+printLocks(true);}                                                         // Dump locks with trace back details
      public String printLocks () {return ""+printLocks(false);}                                                        // Print locks compactly
     }

    void lockMemory (Int I)                                                                                             // Check that the memory area associated with an address is locked. This is crucial in client server mode to ensure that each memory area is processed by one transaction at a time even when there are gaps between remote execution requests while the transaction does something else before accessing the data in the locked area again
     {if (addressToArea == null) return;                                                                                // Only create locks on permanent memory that might be accessed from more than one transaction
      new I()
       {void a()
         {if (remoteExecutionMode() == RemoteExecution.Modes.Local) return;                                             // Require memory to be locked before use in client/server mode.
          final int a = addressToArea.addressToArea(I.i());                                                             // Area from memory address
          if (clientServerMode())                                                                                       // If we are in client server mode then memory accesses can only occur on the server
           {final I i = executing;
            if (remoteExecutionMode() == RemoteExecution.Modes.Client)                                                  // Attempt to access memory on the client rather than through the server
             {stopIn("Memory access being performed through client rather than through server, area:", a,
                     "instruction:\n", i.instructionNumber, "\n", i.traceBack != null ? i.traceBack : "");
             }
            if (remoteExecutionArea() != a)
             {stopIn("On wrong server for area, server:", remoteExecutionArea, "area:", a, executing.traceBack);        // The area associated with the server must match the area associated with the address being dereferenced
             }
           }
         }
        boolean trace() {return false;}
       };
     }

    void freeAllLocks (String TraceBack)                                                                                // Free all the locks held by a transaction
     {zz();
      if (!checkLocks) return;                                                                                          // Ignoring locking
      for (Integer a : locks.locks.keySet()) locks.freeLock(a, TraceBack);                                              // Free each lock
     }

    void freeAllLocksInstruction ()                                                                                     // Create an instruction to free all the locks held by a transaction
     {zz();
      if (!checkLocks) return;
      final String t = traceBack();
      new I()
       {void        a () {freeAllLocks(t);}
        String      v () {return "/* freeAllLocks */";}
        boolean trace () {return false;}
       };
     }

    void freeAllLocksExcept (String TraceBack, Int...Areas)                                                             // Free all the locks held by a transaction except the specifIed ones
     {zz();
      if (!checkLocks) return;                                                                                          // Ignoring locking
      final TreeSet<Integer> x = new TreeSet<>();
      for (Int     a : Areas)                x.add(a.i());
      for (Integer a : locks.locks.keySet()) if (!x.contains(a)) locks.freeLock(a, TraceBack);                          // Free each lock
     }

    void freeAllLocksExceptInstruction (Int...Areas)                                                                    // Create an instruction to free all the locks held by a transaction except the specified ones
     {zz();
      if (!checkLocks) return;
      final String t = traceBack();
      new I()
       {void        a () {freeAllLocksExcept(t, Areas);}
        String      v () {return "/* freeAllLocks */";}
        boolean trace () {return false;}
       };
     }

    Int getLockInstruction (Int Area)                                                                                   // Create an instruction to get a lock for a transaction
     {zz();
      final String t = traceBack();                                                                                     // Record where this lock is being acquired
      if (!checkLocks) return Area;                                                                                     // Ignoring locking
      new I()
       {void        a () {locks.getLock(Area.i(), t);}
        String      v () {return "/* getLock */";}
        boolean trace () {return false;}
       };
      return Area;
     }

    Int freeLockInstruction (Int Area)                                                                                  // Create an instruction to free a lock held by a transaction
     {zz();
      if (!checkLocks) return Area;                                                                                     // Ignoring locking
      final String t = traceBack();
      new I()
       {void        a () {locks.freeLock(Area.i(), t);}
        String      v () {return "/* freeLock */";}
        boolean trace () {return false;}
       };
      return Area;
     }

    String printLocks () {zz(); return locks.printLocks();}                                                             // Print the locks

    void checkAllLocksHaveBeenReleased ()                                                                               // Confirm that all locks have been released unless this is a sub program
     {zz();
      if (!checkLocks) return;                                                                                          // Ignoring locking
      final Memory.Locks L = locks();
      if (L != null && L.size() > 0) errIn("Not all locks were released:", L.dumpLocks());
     }

    Int freeArea (Int Area)                                                                                             // Create an instruction to free a lock held by the current transaction on the specified area of memory
     {zz();
      if (!checkLocks) return Area;                                                                                     // Ignoring locking
      new I()
       {void a ()
         {invalidateComputables(Area);
          locks.locks.remove(Area.i());
         }
        String      v () {return "/* freeArea */";}
        boolean trace () {return false;}
       };
      return Area;
     }
   } // Memory

  interface Locatable {Int getLocation();}                                                                              // The location of an object in memory

  String mainMemoryMd5Sum () {return md5Sum(mainMemory.units);}                                                         // Get md5 sum of main memory

  String memoriesMd5Sum ()                                                                                              // Get md5 sums of memories without changing the state of the program. Useful for confirming that memory contents are as expected during execution without any observable side effects in the executing program.
   {final StringJoiner j = new StringJoiner(", ");
    for (Memory m : memories()) if (m != intMemory() && m != bitMemory) j.add(md5Sum(m.units));
    return "{"+j+"}";
   }

  String printMainMemory()                                                                                              // Print main memory
   {final int [] m = mainMemory.units;
    final int W = 10, N = m.length, n = min(N, W*W*sqrt(W));
    final StringBuilder s = new StringBuilder("Main Memory: "+N+"\n");

    for(int i = 0; i < n; i += W)
     {s.append(f("%4d  ", i));
      for(int j = 0; j < W; j++) s.append(i+j < n ? f("%4d ", m[i+j]) : " ".repeat(W));
      s.append(" |\n");
     }

    return ""+s;
   }

  void freeArea (Int Area) {mainMemory().freeArea(Area);}                                                               // Create an instruction to free a lock held by the current transaction on the specified memory area

  void loadMemory (String File) {mainMemory.loadMemoryInstruction(File);}                                               // Load memory from a file
  void dumpMemory (String File) {mainMemory.dumpMemoryInstruction(File);}                                               // Save memory to a file

//D2 Wide unsigned integers                                                                                             // Create wide unsigned integers from arrays of integers that later on can be used as keys

  abstract class Ui implements Computable                                                                               // A description of a generic wide unsigned integer backed in various ways
   {final String name;                                                                                                  // The name of the wide unsigned integer
    final int    size;                                                                                                  // The width of the wide unsigned integers measured in java integers
    long        areas;                                                                                                  // The areas that contributed to this wide unsigned integer if it has been returned from memory
    boolean         v;                                                                                                  // Whether the wide unsigned integer is valid or not
    final Int   index = new Int("Index");                                                                               // Index temporary variable

    Ui(String Name, int Size) {name = Name; size = Size;}                                                               // Create a wide unsigned integer description

    abstract Int  get (Int Offset);                                                                                     // Get a component of the unsigned wide integer that can fit into a java integer
    abstract void put (Int Offset, Int Value);                                                                          // Set a component of the unsigned wide integer

    void checkValid () {if (immediate() && !v) stop("Key not set to a valid value");}                                   // Check a wide unsigned integer has been set to a valid value

    void checkUiSize (Ui Other)                                                                                         // Compare width of two wide unsigned integers is identical
     {if (immediate() && size != Other.size) stop("Keys have different sizes: ", size, Other.size);
     }

    Int compare (Ui Other)                                                                                              // Compare two wide unsigned integers
     {checkValid(); Other.checkValid(); checkUiSize(Other);
      final Int r = new Int("result").set(0);
      new For(size)                                                                                                     // Compare each component
       {void body(Int Index, Bit Continue)
         {final Int a = get(Index), b = Other.get(Index);
          final Int c = new Int("comparison");                                                                          // Comparison state
          new Itest() {void a() {c.set(Integer.compareUnsigned(a.i(), b.i()));}};                                       // Set comparison result
          new If (c.gt(0))                                                                                              // Find an element greater so stop here as we now know the outcome of the comparison
           {void Then() {r.set(c);}
            void Else()
             {new If (c.lt(0))                                                                                          // Found an element less than so stop here as we know the result of the comparision
               {void Then() {r.set(c);}
                void Else() {Continue.set();}
               };
             }
           };
         }
       };
      return r;
     }

    Int leadingMatch (Ui Other) {return compare(Other).abs();}                                                          // How many of the leading elements match?

    Ui assign (Ui Source)                                                                                               // Assign the referenced wide unsigned int to this one
     {Source.checkValid(); checkUiSize(Source);
      for (int i = 0; i < size; ++i) {index.set(i); put(index, Source.get(index));}                                     // Copy from source to target
      v = true;
      return this;
     }

    TestResult printUi()                                                                                                // Print a wide unsigned integer
     {final TestResult s = new TestResult();
      s.append(f("Unsigned Integer: size: %2d, valid: %d\n", size, v ? 1 : 0));
      s.append(f("%5s  %5s\n", "#", "Value"));
      new ForCount(size)
       {void body(Int Index)
         {final Int v = get(Index);                                                                                     // Generates an instruction so cannot be placed inside another instruction
          new Itest() {void a() {s.r.append(f("%5d  %5d\n", Index.i(), v.i()));}};                                      // Need to be inside a test instruction so that the parameters can be unwrapped
         }
       };
      return s;
     }
   }

  class UiVar extends Ui                                                                                                // A constant wide unsigned integer made of an array integers
   {private final Int[] words;                                                                                          // The wide integer is made from several integers

    UiVar (String Name, int Width)                                                                                      // Create uninitialized variable
     {super(Name, Width);
      words = new Int[Width];
      for (int i = 0; i < Width; ++i) words[i] = new Int(Name+"["+i+"]");
     }

    UiVar (String Name, int...Words)                                                                                    // Create initialized variable
     {super(Name, Words.length);
      v = true;
      words = new Int[Words.length];
      for (int i = 0; i < Words.length; ++i) words[i] = new Int(Words[i]);
     }

    Int  get (Int Offset)                                                                                               // Get a component of the unsigned wide integer that can fit into a java integer
     {final Int r = new Int("result");
      new Itest() {void a() {r.ex(Int.Ops.set, words[Offset.i()]);}};
      return r;
     }

    void put (Int Offset, Int Value)                                                                                    // Set a component of the unsigned wide integer
     {new Itest() {void a() {words[Offset.i()].ex(Int.Ops.set, Value);}};
     }

    void put (int Offset, int Value)                                                                                    // Set a component of the unsigned wide integer
     {words[Offset].set(Value);
     }
   }

  class UiRef extends Ui                                                                                                // A wide unsigned integer held in memory
   {private final Memory.Ref words;                                                                                     // The wide integer is held at this location in memory

    UiRef (String Name, Memory.Ref Ref, int Width)                                                                      // Create a wide integer from constants
     {super(Name, Width);
      words = Ref;
      v = true;
     }

    Int  get (Int Offset)             {return words.getInt(Offset);}                                                    // Get a component of the unsigned wide integer that can fit into a java integer
    void put (Int Offset, Int Value)  {       words.putInt(new Int(Offset), new Int(Value));}                           // Set a component of the unsigned wide integer
   }

//D1 Machine Code                                                                                                       // Generate machine code instructions to implement the program

//D2 Instruction                                                                                                        // An instruction represents code to be executed by a process in a single clock cycle == process step

  abstract class I                                                                                                      // Instructions implement the action of a program
   {final int instructionNumber = program().code.size();                                                                // The number of this instruction
    final String      traceBack = !suppressLocateInstructions ||                                                        // Line at which this instruction was created - suppressible because it imposes a lot of extra processing
     (instructionNumber >= instructionTraceLocation-deltaInstructionTraceLocation &&
      instructionNumber < instructionTraceLocation+deltaInstructionTraceLocation) ? traceBack() : null;
    final String      traceTest =  suppressInstructionCoverage ? null : traceTest();                                    // Line at which this instruction was created up to the enclosing test - suppressible because it imposes a lot of extra processing
    final String       traceSub =  subsTrace;                                                                           // Sub during which this instruction was created
    final boolean        noJump;                                                                                        // The instruction will handle setting the program counter if false
    int                executed = 0;                                                                                    // The number of times executed

    I (boolean NoJump)                                                                                                  // Add this instruction to the code for the process
     {ai();                                                                                                             // Prevent addition of new instructions and allocations while compiling this instruction
      noJump = NoJump;                                                                                                  // Ability to jump
      final Program P = program();                                                                                      // Program we are executing in
      if (immediate())                                                                                                  // Execute instruction immediately via interpretation if in immediate execution mode
       {executing(this);                                                                                                // Show that we are executing an instruction
        P.jtrace = 0;                                                                                                   // Reset number of traces messages produced counter
        P.steps++;                                                                                                      // Step we are executing
        a();                                                                                                            // Execute the action associated with the instruction
        if (trace() && program().jtrace != traces())                                                                    // Check traces written if tracing
         {stop("Wrong number of Java traces generated, got: ", program().jtrace,
               "expected:", traces(), "at:", instructionLocation());
         }
        executing(null);                                                                                                // Show that we are no longer executing an instruction
       }
      else  {P.code.push(this);}                                                                                        // Save instruction in program for later execution if in delayed == non immediate execution mode
     }

    I () {this(true);}                                                                                                  // Add this instruction to the process's code assuming it will not jump

//D3 Overrides                                                                                                          // Methods that modify the behaviour of an instruction

    abstract void a ();                                                                                                 // Override to specify the action to be performed in Java by the instruction
    String        v () {return "";};                                                                                    // Override to specify the Verilog code to be generated for this instruction
    int      traces () {return 1;}                                                                                      // Number of trace records expected - currently this is an override to avoid the difficulty of specifying it via a constructor without keyword parameters
    boolean   trace () {return true;}                                                                                   // Enable tracing

    I c (int I) {            pcConstant(this, I);        return this;}                                                  // Save an integer constant associated with this instructions in the pcConstant array which is decoded ahead of each instruction execution to provide this information during instruction execution in Verilog without having to decode it from the instruction format
    I c (Int I) {if (I.fast) pcConstant(this, I.fastId); return this;}                                                  // Save the index of a fast integer in the program counter indexed array if the supplied integer is indeed a fast integer

    String instructionLocation () {return traceBack != null ? traceBack : traceSub  != null ? traceSub : "";}           // Trace the location at which the instruction was generated
    String instructionLocationAsComment ()                                                                              // Trace the location at which the instruction was generated as a comment
     {if (!suppressLocateInstructions)
       {if (traceBack != null) return "/*" + traceBack.replaceAll("\\n", ", ") + "*/";                                  // Appending trace comments makes the code easier to debug but inhibits code compression
        if (traceSub  != null) return "/*" + traceSub .replaceAll("\\n", ", ") + "*/";
       }
      return "";
     }

//D3 Verilog                                                                                                            // Generate Verilog for an instruction

    String interiorVerilog ()                                                                                           // Generate the interior Verilog code for an instruction
     {program().vtrace = 0;                                                                                             // Count number of trace calls made in instruction
      final String        v = removeTracing(v());                                                                       // Generate Verilog and remove tracing if requested
      final StringBuilder s = new StringBuilder();                                                                      // Generated code
      if (noJump)  s.append("pc <= pc + 1; ");                                                                          // Next instruction
      s.append(v);                                                                                                      // Generated code

      if (trace())
       {if (program().vtrace != traces())                                                                               // Complain if the wrong number of vtrace calls were generated
         {stop("Wrong number of calls to vtrace, got:", program().vtrace,
               "expected:", traces(), "at:", instructionLocation());
         }
        if (program().vtrace == 0 && !suppressInstructionTracing)                                                       // Write current location to Verilog trace log if no trace was supplied and tracing is not being suppressed
         {s.append(vTrace("%8d Location: %s", "pc", q(instructionLocationAsComment())));
         }
       }
      return ""+s;                                                                                                      // Generated code
     }

    String formatVerilogCode (String Verilog)                                                                           // Verilog code for an instruction
     {final StringBuilder s = new StringBuilder();
      s.append(" : begin "+trimRightAndPad(Verilog, padVerilog*2));                                                     // Instruction numbers followed by code
      s.append(" end");
      s.append(instructionLocationAsComment());                                                                         // Trace Java program location that generated the first instance of the instruction so that the Verilog code can be tied back to the Java code
      s.append("\n");
      return ""+s;                                                                                                      // Generated code
     }
   } // I

  abstract class Itest extends I                                                                                        // Create a test instruction whoich ios expected to do some printing or other dbugging and consequently will become an empty instruction in the generated verilog. Obviously we do not want a lot of empty operations in the Verilog code so production code should not contain tests.
   {Itest() {super(true);}
    boolean trace() {return false;}
   }

  final class Label                                                                                                     // Label jump targets in the program
   {int offset;                                                                                                         // The instruction location to which this label applies
    Label ()    {set(); program().labels.push(this);}                                                                   // A label assigned to an instruction location
    void set () {offset = program().code.size();}                                                                       // Reassign the label to an instruction
   } // Label

  void appendJavaTrace (String Message) {appendFile(traceFiles.java$(), Message);}                                      // Append to the Java trace file

  void jTrace (String Message)                                                                                          // Trace a Java instruction by writing a message to the Java trace file unless the instruction has suppressed tracing
   {++program().jtrace;                                                                                                 // Count trace records written
    if (suppressInstructionTracing) return;                                                                             // Suppress instruction tracing
    if (!executing().trace()) return;                                                                                   // Not tracing this instruction
    appendJavaTrace(Message+"\n");                                                                                      // Write tracing message
   }

  String vTrace (String Format, String...Message)                                                                       // Generate Verilog code to write a message to the Verilog trace log
   {++program().vtrace;
    if (!compiling().trace()) return "";                                                                                // Suppress tracing for this instruction
    final StringBuilder s = new StringBuilder();
    s.append("$fdisplay(traceFile, "+q(Format));
    for(int i = 0; i < Message.length; ++i) s.append(", "+Message[i]);
    s.append("); $fflush(traceFile);");
    return suppressInstructionTracing ? ""+s : "`ifndef SYNTHESIS "+s+" `endif";
   }

// D2 Execute                                                                                                           // Execute the code in the current program

  class Execute                                                                                                         // Execute some or all of the code
   {final int  start;                                                                                                   // Start  instruction
    final int finish;                                                                                                   // Finish instruction

    static class Build
     {Integer  start;                                                                                                   // Start  instruction
      Integer finish;                                                                                                   // Finish instruction

      Build  start (int Start)  {start  = Start;  return this;}
      Build finish (int Finish) {finish = Finish; return this;}
     }

    Execute(Build Build)                                                                                                // Finalize the execution request
     { start = Build.start  != null ? Build.start  : 0;
      finish = Build.finish != null ? Build.finish : codeSize();

      executeInstructions();
     }

    void executeInstructions ()                                                                                         // Execute the code of the program
     {currentPc = pc = start;                                                                                           // Reset program counter to start of program

      for(steps = 0; steps < maxSteps && pc >= 0 && pc < finish; ++steps)                                               // Execute each instruction within a specified number of steps
       {final I i = code.elementAt(pc);
        try
         {currentPc = pc++;                                                                                             // This is the anticipated next instruction, but the instruction can set it to effect a branch in execution flow
          executing = i;                                                                                                // Currently executing instruction
          jtrace    = 0;                                                                                                // Number of java trace records produced

          if (!suppressInstructionCoverage && i.traceTest != null)                                                      // Update instruction coverage by location in Java code where instruction was generated
           {instructionCover.get(i.traceTest).count++;
           }

          i.a();                                                                                                        // Execute the instruction
          i.executed++;                                                                                                 // Count the executions of the instruction
          if (i.trace())                                                                                                // Check tracing
           {if (jtrace != i.traces())                                                                                   // Wrong number of trace calls
             {stop("Wrong number of Java traces generated, got:", jtrace, "expected:", i.traces(),
                   "at:", i.instructionLocation());
             }
            if (jtrace == 0) jTrace(f("%8d Location: %s", currentPc, i.instructionLocationAsComment()));                // Append location to Java trace log as no tracing was performed
           }

          executing = null;                                                                                             // Show no instruction currently being executed
         }
        catch(Exception E)
         {final I j = executing;
          if (j == null) stop("Exception:", E, "while executing:", traceBack(E));
          else stop("Exception:", E, "\nin instruction id:", j.instructionNumber,
           "Instruction defined at:", j.traceBack, "\nwhile executing:", traceBack(E));
         }
       }
     }
   }

  void execute ()                                                                                                       // Execute the current code
   {if (immediate())                                                                                                    // The code has already been executed interpretively and, optionally, that is all that is required
     {if (checkLocks) checkAllLocksHaveBeenReleased();
      return;
     }
    if (codeSize() == 0) stop("No code to execute");                                                                    // Complain if there is no code to execute

    if ( initializedForExecution) stop("Already executed");                                                             // The idea is to produce a complete program the first time
    if (!initializedForExecution) traceFiles.delete_java();                                                             // Clear Java trace file at first execution of main program
    if (!initializedForExecution) dumpProgramState("Finished");                                                         // Dump program state at end of execution

    intMemory().reallocate(nextIntId);                                                                                  // Resize integer memory now we know how big to make it
    bitMemory().reallocate(nextBitId);                                                                                  // Resize boolean memory now we know how big to make it

    if (!suppressInstructionCoverage) initializeInstructionCoverage();                                                  // Update instruction coverage by location in Java code where instruction was generated
    if (!generateVerilog) say(f("            Code size: %,12d", codeSize()));                                           // Code size check unless we are executing Verilog in which case the code size will be printed after the preparation of the Verilog equivalent so that the uncompressed code size can be compared with the compressed code size

    for(int i = 0, N = numberOfServers(); i < N; ++i)                                                                   // Start all the requested servers. The code up to here is executed by the client and by each server,  The servers wait here to process requests from the client, the client continues to execute its code transferring work to each server every time it needs access to memory
     {final UnixDomainServer s = unixDomainServers[i] = new UnixDomainServer(i)                                         // Start server on known socket
       {final ByteBuffer processMessage(ByteBuffer Message)                                                             // Process a message sent to the server on the server and send the processing results from the server back to the client
         {program().currentServerInputMessage = Message;                                                                // The received message becomes the buffer to be unpacked by the server code

          final int firstLine = Message.getInt(1*Integer.BYTES);                                                        // First instruction to be executed
          final int lastLine  = Message.getInt(2*Integer.BYTES);                                                        // Execute up to this instruction
          new Execute(new Execute.Build().start(firstLine).finish(lastLine));                                           // Execute requested instructions
          return currentServerExputMessage();
         }
       };
      if (s.onClient && initializationCodeSize > 0)                                                                     // Tell each server to execute its initialization code if there is any
       {final ByteBuffer m = ByteBuffer.allocate(3*Integer.BYTES);
        m.putInt(m.capacity()); m.putInt(0); m.putInt(initializationCodeSize); m.flip();
        s.writeMessageToSocketAndReadResponse(m);
       }
      if (unixDomainServers[0].onServer) return;                                                                        // Only one server per client program
     }

    initializedForExecution = true;                                                                                     // The program is now ready for execution

    new Execute(new Execute.Build());                                                                                   // Execute instructions

    if (steps >= maxSteps && pc >= 0 && pc < codeSize()) stop("Out of steps after step:", steps);                       // Show ran out of steps
    if (!generateVerilog)
     {final int c = codeSize(), v = ints.size() + bits.size();
      say(f("            Execution: %,12d, code: %,4d, vars: %,4d", steps, c, v));                                      // Show number of steps unless we are going to print this in during the Verilog process
     }
    if (subs .size() > 0) stop("Subroutine starts contains:",  subs);                                                   // Confirm that all subroutine opens had matching closes
    if (checkLocks) checkAllLocksHaveBeenReleased();                                                                    // Optionally confirm that all locks have been released

    UnixDomainServer.closeClientUnixDomainSockets();                                                                    // Close all opened sockets to servers

    printProgramExecutionStatistics();                                                                                  // Statistics on program and its execution

    if (generateVerilog && (inJob("sc") || !github_action))                                                             // Run Verilog if local or in the Silicon Compiler container. OpenRAM runs on an Ubuntu 20 which uses an incompatible version of iverilog
     {final GenerateVerilog      g = new GenerateVerilog();                                                             // Generate corresponding Verilog code
      final StringBuilder  message = new StringBuilder(g.message());                                                    // Message describing outcome of execution (all on one line)
      final StringBuilder     json = new StringBuilder(g.json   ());                                                    // Json describing outcome of execution (all on one line)
      final String           scCmd = github_action                                                                      // Silicon compiler command to perform ASIC flow
        ? substitute("""
cd {f}; python3 {p}                                                                                                     # Silicon compiler command already inside container
""",
"f", verilogTestFolder.folder,                                                                                          // Work folder
"p", verilogTestFolder.py())                                                                                            // Python file

        : substitute("""
cd {f} && docker run {c} --rm --network host -v {f}:{n} -w {n} "{i}" python3 {p}                                        # Silicon compiler command running a new container
""",
"c", "", //"--userns=keep-id",                                                                                          // Use the same userid inside the container to avoid file permission problems
"f", verilogTestFolder.folder,                                                                                          // Work folder
"i", siliconCompilerImageLocal,                                                                                         // Python to run in which image
"n", fp(verilogTestFolder.folder),                                                                                      // Folder name in container - which we control
"p", verilogTestFolder.py());

      final String ysCmd = substitute("""
cd {f}; yosys -q {y}                                                                                                    # Yosys command
""", "f", verilogTestFolder.folder, "y", verilogTestFolder.ys());
                                                                                                                        // Yosys command
      g.generateSiliconCompiler(); if (runSiliconCompiler) say("C=sc; " + scCmd);                                       // Generate python to drive silicon compiler
      g.generateYosys();           if (runYosys)           say("C=ys; " + ysCmd);                                       // Generate tcl to drive Yosys
      g.lef();                                                                                                          // Generate LEF files
      g.gds();                                                                                                          // Generate gds files to match lef files

      if (runVerilog)                                                                                                   // Run Verilog
       {traceFiles.delete_v();                                                                                          // Clear Verilog trace file
        final StringBuilder s = new StringBuilder();
        final boolean       r = github_action || aws_run;                                                               // Running remotely
      //final String        v = "vvp -M../../vpi -mwall_time " +testName();                                             // Command to run Verilog simulation
        final String        v = "vvp " +testName();                                                                     // Command to run Verilog simulation

        s.append(substitute("cd {f}; rm -f {n}; iverilog -g2012 -o {n} {v} && {t} vvp {n}",                             // Construct icarus Verilog command
                            "f", verilogTestFolder.folder,
                            "n", testName(),
                            "v", verilogTestFolder.v(),
                            "t", github_action || aws_run ? "" : f("timeout %ds ", verilogTimeOut)));                   // Time out if running locally.  The program will return a code of 124 if it times out

        final ExecCommand x = new ExecCommand(s);                                                                       // Execute Verilog commands
        message.append(f(" %11.2f seconds for: %s",                    x.timer.seconds(), x.command));                  // Execution time of command in message
        json   .append(f(", \"seconds\": %11.2f, \"command\": \"%s\"", x.timer.seconds(), x.command));                  // Execution time of command in json

        ok(readFileAsString(traceFiles.v$()).equals(readFileAsString(traceFiles.java$())));                             // Compare corresponding Java and Verilog trace files -  says failed if it fails and provides a traceback

        if (runSiliconCompiler && inJob("sc"))                                                                          // Run synthesis in a docker container containing silicon compiler and the associated tools needed for ASIC
         {final ExecCommand X = new ExecCommand(scCmd);                                                                 // Execute silicon compiler commands
          message.append(f(" %11.2f seconds for: %s",                    X.timer.seconds(), X.command));                // Execution time of command in message
          json   .append(f(", \"seconds\": %11.2f, \"command\": \"%s\"", X.timer.seconds(), X.command));                // Execution time of command in json
         }

        if (runYosys)                                                                                                   // Run Yosys to get a faster check on whether the Verilog can be synthesized
         {final ExecCommand X = new ExecCommand(ysCmd);                                                                 // Execute silicon compiler commands
          message.append(f(" %11.2f seconds for: %s",                    X.timer.seconds(), X.command));                // Execution time of command in message
          json   .append(f(", \"seconds\": %11.2f, \"command\": \"%s\"", X.timer.seconds(), X.command));                // Execution time of command in json
          ok(X.exitCode == 0);                                                                                          // Check return code from Yosys
         }
       }

      say(message);                                                                                                     // Report Verilog statistics
      appendFile(verilogLogFolder.log$(),  message+ "\n");                                                              // Log in text format
      appendFile(verilogLogFolder.json$(), "{"+json+"}\n");                                                             // Log in json format
     }

    if (inJob("or") || !github_action)                                                                                  // OpenRAM if in OpenRAM container or on local machine
     {//for(VerilogArrays.Array    a : verilogArrays.arrays())    if (runOpenRAM) a.openRam()                           // Read only memory
      //for(Memory                 m : memories())                if (runOpenRAM) m.openRam();                          // Random access memory - OpenRAM maxes out at 4K
     }
   }

  void initializeInstructionCoverage ()                                                                                 // Initialize instruction coverage by location in Java code of each new instruction encountered
   {for (I i: program().code)
     {if (!instructionCover.containsKey(i.traceTest)) instructionCover.put(i.traceTest, new Counter());                 // Only initialize if we have not seen this instruction before and have already started recording execution counts for it
     }
   }

  void variableNotSet (String Type, String Name, int Id, boolean Constant, String TraceBack)                            // Variable not yet set message
   {final I i = executing();                                                                                            // Instruction executing reference to unset variable
    final StringBuilder m = new StringBuilder(Type+" variable not yet set!");                                           // Message
    m.append(" Id: "+Id);                                                                                               // Id of variable
    if (clientServerMode) m.append(", remote mode: "+remoteExecutionMode+", Area: "+remoteExecutionArea);               // Execution mode
    if (Name != null) m.append(" Name: "+Name);                                                                         // Name if known
    if (Constant)     m.append(" constant");                                                                            // Constant or variable
    m.append("\nDefined at:\n"+TraceBack);                                                                              // Variable defined here
    if (i != null)
     {m.append("\nReferenced at instruction:\n"+i.instructionNumber+"\n");                                              // Variable referenced here
      if (i.traceBack != null)
       {m.append(i.traceBack);
       }
      else m.append("Set instructionTraceLocation to the previous instruction number and rerun\n");                     // Variable referenced here
     }
    m.append("\n====\n");
    stop(m);                                                                                                            // Stop with message
   }

  String messageIn (Object...Message)                                                                                   // Stop inside an instruction with a trace back to the code that generated the instruction
   {final StringBuilder m = saySb(Message);
    final I i = executing();                                                                                            // Instruction requesting stop
    m.append("\nOccurred in instruction "+(i != null ? i.instructionNumber : "")+" access area: "+remoteExecutionArea+" in mode: "+remoteExecutionMode);
    if (i != null && i.traceBack != null)                                                                               // Traceback to requesting instruction available
     {m.append(" at:\n"+i.traceBack);
      m.append("\n====\n");
     }
    else m.append("\n");
    return ""+m;
   }

  void stopIn (Object...Message) {stop(messageIn(Message));}                                                            // Stop inside an instruction with a trace back to the code that generated the instruction
  void  errIn (Object...Message) { err(messageIn(Message));}                                                            // Report an error inside an instruction with a trace back to the code that generated the instruction

//D2 Dump                                                                                                               // Dump the state of the program at requested locations during execution of both Java and Verilog so that the evolution of memories, variables, registers can be confirmed

  class DumpLocations                                                                                                   // Create a dump location definition to write the title of the dump without having to use string parameters which do not seem to work on icarus Verilog
   {final Stack<Location> locations = new Stack<>();                                                                    // Locations in the code at which dumps have been requested
    final TreeSet<String>   defined = new TreeSet<>();                                                                  // Location dump routines defined

    class Location                                                                                                      // Create a dump location definition to write the title of the dump without having to use string parameters which do not seem to work on icarus Verilog
     {final int location;                                                                                               // Location in program of dump
      final String title;                                                                                               // Title of dump

      Location (int Location, String Title)
       {location = Location; title = Title;
        locations.push(this);
       }

      String called () {return f("dumpLocation_"+location+"(); ");}                                                     // The name of the dump location

      String define ()                                                                                                  // Define a dump location
       {final String n = called();
        if (defined.contains(n)) return ""; else defined.add(n);                                                        // The dump routine should only be defined once
        return  substitute("""

  task automatic {name}                                                                                                 // Write dump title
    begin
`ifndef SYNTHESIS
      $fwrite(traceFile, "{title} %8d steps, %8d pc\\n", steps, pc);                                                    // Write location in program
      $fflush(traceFile);
`endif
    end
  endtask
""", "name", called(), "title", title);
       }
     } //Location
   } //DumpLocations

//void initializeJavaMemory () {for(Memory m : memories()) for (int i = 0, N = m.size(); i < N;++i) m.units[i] = 0;}    // Clear all of memory to zero
  void dumpJavaMemories ()     {for(Memory m : memories()) appendJavaTrace(m.dumpJavaMemoryInDecimal());}               // Dump all the memories

  void initializeJavaVars ()                                                                                            // Initialize Java variables so that they start with a known value despite being invalid because the valid bit is not tracked in the Verilog version
   {for (Int i : ints()) if (!i.constant) {i.i(-1);     i.v = false;}
    for (Bit b : bits()) if (!b.constant) {b.i = false; b.v = false;}
   }

  StringBuilder dumpAllJavaVariables ()                                                                                 // Dump all memories and variables to the Java trace file
   {final StringBuilder s = new StringBuilder();
    for (Int  i  : ints())                                                                                              // Dump ints
     {s.append(f("Int  %8d ==    %s%8d", i.id, (i.fast ? "*" : " "), lui(i.i)));                                        // Take underlying value regardless of whether the integer has been set because whether the integer has been set is not available on Verilog yet the traces must match
      if (i.name != null) s.append(" "+i.name);
      s.append('\n');
     }
    for (Bit b : bits())                                                                                                // Dump bools
     {if (b.nd) continue;                                                                                               // Omit bools that were created as a result of testing the validity of an Int because the Verilog code does not retain this information
      s.append(f("Bit  %8d ==    %8d", b.id, b.i ? 1 : 0));
      if (b.name != null) s.append(" "+b.name);
      s.append('\n');
     }
    return s;
   }

  void dumpJavaVariables () {appendJavaTrace(""+dumpAllJavaVariables());}                                               // Dump all memories and variables to the Java trace file

  void dumpJava ()                                                                                                      // Dump all memories and variables to the Java trace file
   {dumpJavaMemories();
    dumpJavaVariables();
   }

  String dumpProgramLocation () {return f("%8d steps, %8d pc", steps, pc-1);}                                           // Current location in program

  void dumpProgramState (String Title)                                                                                  // Dump program memories and variables
   {new I()
     {void    a()     {appendJavaTrace(Title+" "+dumpProgramLocation()+"\n"); dumpJava();}
      String  v()     {return dumpLocations.new Location(instructionNumber, Title).called()+dumpVerilog();}             // Dump entire state of program: memories, variables, registers
      boolean trace() {return false;}
     };
   }

  void dumpProgramMemories (String Title)                                                                               // Dump program memories
   {new I()
     {void    a()     {appendJavaTrace(Title+" "+dumpProgramLocation()+"\n");               dumpJavaMemories()   ;}
      String  v()     {return dumpLocations.new Location(instructionNumber, Title).called()+dumpVerilogMemories();}
      boolean trace() {return false;}
     };
   }

  void dumpProgramVariables (String Title)                                                                              // Dump program variable
   {new I()
     {final int location = codeSize()-2;                                                                                // Record instruction location
      void    a()     {appendJavaTrace(Title+" "+dumpProgramLocation()+"\n");               dumpJavaVariables()   ;}
      String  v()     {return dumpLocations.new Location(instructionNumber, Title).called()+dumpVerilogVariables();}
      boolean trace() {return false;}
     };
   }

  <A> void ok (Supplier<A> A, String B)                                                                                 // Test a result of delayed execution against a known result while the program is still executing
   {new I()
     {void   a() {if (!ok(""+A.get(), ""+B)) if (traceBack != null) say("====\n", traceBack);}
      String v() {return "/* ok */";}
      boolean trace() {return false;}
     };
   }

//D2 Instruction counts                                                                                                 // Count the number of instructions in each subroutine minus the instructions supplied by called subroutines

  int codeSize () {return program().code.size();}                                                                       // Number of instructions in current program

  void printReadWriteUsage ()                                                                                           // Print integers with most reads and writes
   {if (suppressIntegerUsageStatistics || ints().size() == 0) return;                                                   // No integers were used

    class RW                                                                                                            // Total read write activity for each integer
     {final Int i;
      final int n;
      RW (Int I, int N) {i = I; n = N;}
     }

    final Stack<RW> sorted = new Stack<RW>();
    for (Int i: ints()) sorted.push(new RW(i, i.nr0 + i.nr1 + i.nr2 + i.nw + i.dup + i.reads + i.writes));              // Number of reads and writes via instruction processing, number of duplications, number of reads and writes outside instructions

    sorted.sort((a, b) -> Integer.compare(b.n, a.n));
    while (sorted.size() > 10) sorted.pop();                                                                            // Keep at most this entries

    say("Read/write statistics for integers:", ints.size());                                                            // Header
    say(f("%5s  "+"%5s  "+"%5s  "+"%5s  "+"%5s  "+ "%5s  "+"%5s  "+"%5s  "+"%5s  "+"%5s%s\n",
          "#",    "id",   "N",    "mw",  "write", "r0",  "r1",  "r2",  "dup", "read", "  Name"));

    for (int I = 0; I < sorted.size(); ++I)                                                                             // Each integer
     {final RW  j = sorted.elementAt(I);
      final int n = j.n;
      final Int i = j.i;
      say(f("%5d  "+"%5d  "+"%5d  "+"%5d  "+"%5d  "+   "%5d  "+"%5d  "+"%5d  "+"%5d  "+"%5d%s\n",
             I,      i.id,   n,      i.nw,   i.writes, i.nr0,   i.nr1,  i.nr2,  i.dup,  i.reads,
          i.name != null ? "  " + i.name : ""));
      say(i.traceBack);
     }
   }

/*void printReadWriteUsage ()                                                                                           // Print reads and writes for each integer
   {if (suppressIntegerUsageStatistics || ints().size() == 0) return;                                                   // No integers were used
    final List<List<Integer>> columns = new ArrayList<>();
    for (int j = 0; j < 10; ++j) columns.add(new ArrayList<>());                                                        // Count of columns requiring statistics

    say("Read/write statistics for integers:", ints.size());                                                            // Header
    say(f("%5s  %5s  %5s  %5s  %5s  %5s  %5s  %5s  %5s  %5s  %5s%s\n",
          "id", "Read", "Write", "mw+", "write", "r0+", "r1+", "r2+", "dup+", "read+", "bint", "  Name"));

    for (Int i : ints())                                                                                                // Each integer
     {final int   r = i.nr0 + i.nr1 + i.nr2 + i.dup + i.reads + i.bint;                                                 // Total reads
      final int   w = i.nw  + i.writes;                                                                                 // Total writes
      final int[] v = {r, w, i.nw, i.writes, i.nr0, i.nr1, i.nr2, i.dup, i.reads, i.bint};

      for (int j = 0; j < v.length; ++j) columns.get(j).add(v[j]);

      if (false && r == 0)                                                                                              // These occur too often so investigate why they do
       {say(f("%5d  %5d  %5d  %5d  %5d  %5d  %5d  %5d  %5d  %5d  %5d%s\n",
          i.id, r, w, i.nw, i.writes, i.nr0, i.nr1, i.nr2, i.dup, i.reads, i.bint,
          i.name != null ? "  " + i.name : ""));
        say(i.traceBack);
       }
     }

    for (List<Integer> c : columns) c.sort(Integer::compare);                                                           // Sort each column so that median, minimum and maximum can be obtained directly.

    final StringBuilder s = new StringBuilder();
    s.append(f("%-5s", "Min")); for (List<Integer> c : columns) s.append(f("%7d", c.getFirst())); s.append("\n");       // Minimum
    s.append(f("%-5s", "Max")); for (List<Integer> c : columns) s.append(f("%7d", c.getLast()));  s.append("\n");       // Maximum

    s.append(f("%-5s", "Avg"));                                                                                         // Average
    for (List<Integer> c : columns)
     {s.append(f("%7d", (int)Math.round(c.stream().mapToInt(Integer::intValue).average().orElse(0))));
     }
    s.append("\n");

    s.append(f("%-5s", "Zero"));                                                                                        // Number of zero values in each column.
    for (List<Integer> c : columns)
     {final long n = c.stream().filter(x -> x == 0).count();
      s.append(f("%7d", n));
     }
    s.append("\n");
    say(""+s);
   }
*/
  void printExecutionCoverageForTest ()                                                                                 // Print the number of instructions executed and not executed by this test
   {int e = 0, n = 0, t = 0;                                                                                            // Executed, not executed, most executed, total executed

    for (I i : program().code)                                                                                          // Each instruction
     {final int x = i.executed;
      t += x; if (x == 0) ++n; else ++e;
     }
    final int cp = 100*e/(e+n);
    say(f("Instruction execution cover: %4d%%, total: %8d  %s", cp, t, testName()));
   }

  static void printExecutionCoverageGlobal (Integer Max)                                                                // Print the locations in the java code that produced instructions that were never tested
   {int n = 0;
    boolean print = true;
    for (String t : instructionCover.keySet())                                                                          // Each Java location that generated an instruction
     {final Counter c = instructionCover.get(t);
      if (c.count == 0)                                                                                                 // Print details of instructions never executed
       {++n;
        if (print) say(f("%4d  Instruction not executed:\n%s", n, t));
       }
      if (print && Max != null && n == Max)                                                                             // Stop printing if the report gets too big and an output limit has been requested
       {say("Terminating instructions not executed report due to size limit:", Max);
        print = false;
       }
     }
    if (instructionCover.size() > 0 && n == 0) say("All generated instructions executed at least once");
    if (instructionCover.size() > 0 && n  > 0)
     {final int i = instructionCover.size();
      say(f("Number of instructions generated but not executed is: %d/%d = %d%%", n, i, 100*n/i));                      // Conflicts with instruction execution cover for test ifThen
     }
   }

  static void executionStatistics ()                                                                                    // Execution statistics
   {if (suppressExecutionStatistics) return;                                                                            // Suppress print if necessary
    if (wastedReads .size() > 0) say("Wasted Reads:\n",  wastedReads);
    if (wastedWrites.size() > 0) say("Wasted Writes:\n", wastedWrites);
   }

  void printProgramExecutionStatistics ()                                                                               // Execution statistics for program
   {//printReadWriteUsage();                                                                                            // Print read write usage of integers
    //printExecutionCoverageForTest();                                                                                  // Print details of which instructions were executed and which were not
    //say(f("%d integers, %d fast integers, %d bits", nextIntId, nextFastIntId, nextBitId));                            // Numbers of variables
   }

//D1 Verilog                                                                                                            // Generate Verilog

  class GenerateVerilog                                                                                                 // Generate Verilog
   {final String                          name = testName();                                                            // Name of test
    final String                        source = fnx(mainFileName());                                                   // Main source file
    final String                      dateTime = dateTime();                                                            // Date and time of test
    final int                        execSteps = steps;                                                                 // Number of execution steps
    final int                         codeSize = codeSize();                                                            // Original uncompressed code size
    final int                  instructionSets;                                                                         // Number of instruction equivalence classes
    final BufferedWriter                   out;                                                                         // Write Verilog to the file represented by this writer
    final String                      traceFile = traceFiles.v();                                                       // Trace file name relative to Verilog code
    final String                       codeFile = verilogTestFolder.v$();                                               // Code file
    final String                         indent = " ".repeat(6);                                                        // Indentation for Verilog code
    final int                        sizeMemory = mainMemory != null ? mainMemory.size() : 0;                           // Size of memory
    final int                      numberOfInts = nextIntId;                                                            // Number of integers needed
    final int                      numberOfBits = nextBitId;                                                            // Number of booleans needed
    final String                  dimensionInts = ""+(nextIntId-1);                                                     // Number of integers needed
    final String                  dimensionBits = ""+(nextBitId-1);                                                     // Number of booleans needed
    final InstructionMatches instructionMatches = new InstructionMatches();                                             // Mapping from instructions to blocks of matching instructions
    final VerilogArrays.Array   pcConstantArray;                                                                        // Instruction to variable or memory used by the instruction. Mapped to read only memory so that Yosys does not expand them into registers. Prefetched one instruction in advance to keep the main instruction loop fully occupied except at branches where a one instruction wait has to be inserted to allow the prefetch loop to get ahead again.
    final VerilogArrays.Array   pcMatchSetArray;                                                                        // Constants in instructions identified by program counter as above.

    void put (final String Verilog)                                                                                     // Write some Verilog
     {try {out.write(Verilog);}
      catch(Exception e) {stop("Unable to write to file:", codeFile, e, fullTraceBack(e));}
     }

    String message ()                                                                                                   // Message describing statistics
     {return f("%s:  %30s  %,9d execution,  %3d after,  %,9d before, %7.4f percent",
               dateTime,  source+"."+name, execSteps, instructionSets, codeSize, percent());
     }

    String json ()                                                                                                      // Json describing statistics
     {final StringBuilder s = new StringBuilder();
      s.append(f(("'log': 'verilogStatistics', 'dateTime': %s, 'sourceFile': %s, 'testName': %s,"+
                " 'executionSteps': %8d, 'instructions': %4d, 'codeSize': %8d, 'percent': %9.4f").replaceAll("'", "\""),
                q(dateTime),  q(pV(source)), q(pV(name)), execSteps, instructionSets, codeSize, percent()));

      s.append(f( ", \"suppressInstructionTracing\" : \"%d\"",  suppressInstructionTracing ? 1 : 0));                   // Do not write a trace record for each instruction - the dump of program state at the end of the run will be the test of whether the program ran as expected
      s.append(f( ", \"suppressLocateInstructions\" : \"%d\"",  suppressLocateInstructions ? 1 : 0));                   // Add trace comments to trace output to locate the point in the Java code at which the Verilog was generated - requires a lot of memory
      s.append(f(       ", \"compressInstructions\" : \"%d\"",        compressInstructions ? 1 : 0));                   // Compress out identical instructions
      s.append(f(  ", \"compressInstructionLabels\" : \"%d\"",   compressInstructionLabels ? 1 : 0));                   // Reduce the instruction loop case statement by using an array to find the first instruction in the equivalence class associated with each instruction and recording that single instruction id as the sole label for each case statement possibilities
      s.append(f(            ", \"generateVerilog\" : \"%d\"",             generateVerilog ? 1 : 0));                   // Generate Verilog version of each program
      s.append(f(                 ", \"runVerilog\" : \"%d\"",                  runVerilog ? 1 : 0));                   // Execute  Verilog version of each program
      s.append(f(",          \"runSiliconCompiler\" : \"%d\"",          runSiliconCompiler ? 1 : 0));                   // Run synthesis
      if (github_commit_sha != null) s.append(f(", \"github_commit_sha\" : \"%s\"", github_commit_sha));                // Commit sha if available
      return ""+s;
     }

    double percent ()                                                                                                   // Percentage reduction in program size after compression based on interior Verilog for each instruction
     {final int m = instructionSets, c = code.size();
      return 100 * (c - m) / (double)c;
     }

    GenerateVerilog ()                                                                                                  // Generate the Verilog corresponding to the Java code
     {int countInstructionSets = 0;                                                                                     // Count of instructions in instruction set before we make it final

      for(I i : code) {compiling(i); instructionMatches.add(i);}                                                        // Match instructions
      pcConstantArray = verilogArrays().new Array("pcConstant", pcConstant());                                          // Instruction to variable or memory used by the instruction. Defined here so that the state enum can be generated
      pcMatchSetArray = verilogArrays().new Array("pcMatchSet", instructionMatches.pcMatchSet());                       // Translate instruction numbers to first instances of that instruction to compress labels on execution loop case statement
      if (!suppressLocateInstructions) printInstructionLocations();                                                     // Create a file showing the traceback at the time each instruction was created

      try {out = Files.newBufferedWriter(Path.of(codeFile));}
      catch(Exception e) {stop("Unable to open file:", codeFile, e, fullTraceBack(e)); throw new RuntimeException(e);}

      /*Module*/put(substitute("""
`ifdef SYNTHESIS
module {name} (                                                                                                         // Bint machine - callable module for synthesis
""", "name", name));

//    for(Int i : ints) if (i.in)  put("  input  wire[31:0] i_"+i.name+",\n");                                          // Input ports  - silicon compiler cannot handle logic or integer or signed in port definitions
//    for(Int i : ints) if (i.out) put("  output reg [31:0] o_"+i.name+",\n");                                          // Output ports - silicon compiler cannot handle logic or integer or signed in port definitions
//    for(Bit b : bits) if (b.in)  put("  input  wire       i_"+b.name+",\n");                                          // Input ports  - silicon compiler cannot handle logic or integer or signed in port definitions
//    for(Bit b : bits) if (b.out) put("  output reg        o_"+b.name+",\n");                                          // Output ports - silicon compiler cannot handle logic or integer or signed in port definitions

      /*Parameters*/put(substitute("""
  input wire clock,                                                                                                     // Clock pin
  input wire reset,                                                                                                     // Reset
  output wire[31:0] o_pc);                                                                                              // This is just to create some output so that Yosys does not collapse the chip to nothing because it does not produces any output
`else
module {name};                                                                                                          // Bint machine - standalone for execution
`endif
""", "name", name));

        /*Execution State Variables*/put("""
`ifndef SYNTHESIS
  reg                 clock;                                                                                            // Program clock to drive instruction execution
  wire                reset;                                                                                            // Program reset
`endif
  reg[31:0]              pc;                                                                                            // Program counter for stepping through user code
  reg[31:0]           steps;                                                                                            // Counter for number of steps executed
  integer         traceFile;                                                                                            // Write Verilog trace records to this file
`ifdef SYNTHESIS
  assign o_pc = pc[31:0];                                                                                               // Prevent Yosys collapsing the chip to nothing
`endif
""");

      if (nextFastIntId > 0) createFastInts();                                                                          // Create array of fast integers if any have been used

      for(VerilogArrays.Array a : verilogArrays.arrays()) put(a.connectModule());                                       // Connect to Verilog array modules
      for(Memory m              : memories              ) put(m.instantiateModule());                                   // Instantiate each memory

      /*Execute*/put(s("""

`ifndef SYNTHESIS
  initial begin
    #10;                                                                                                                // Let all the initialization complete
    clock = 0; steps = 0;                                                                                               // Initialize the clock - failure to do this will result in an infinite loop as the clock cannot transition on an undefined value
    forever #1 begin                                                                                                    // Let the clock run
      clock = ~clock;                                                                                                   // Execute instructions
      if (!clock) steps = steps + 1;                                                                                    // Number of steps executed - one per clock cycle
      if (steps >= {maxSteps}) begin $fclose(traceFile); $finish; end                                                   // Upper limit on number of steps for this program
    end
  end                                                                                                                   // Execute instructions
  always @(posedge clock) begin                                                                                         // Decode and execute instructions by iterating a case statement
`else                                                                                                                   // Clock - only needed during icarus Verilog simulation not during synthesis
  always_ff @(posedge clock) begin                                                                                      // Decode and execute instructions by iterating a case statement
`endif                                                                                                                  // Clock - only needed during icarus Verilog simulation not during synthesis
""",
"maxSteps", ""+maxSteps
));

      if (!compressInstructions || !compressInstructionLabels)                                                          // No compression of instruction labels
        /*Execute case*/put("""
    case(pc)
""");
      else                                                                                                              // Compress instruction labels
        /*Execute case*/put(substitute("""
    case ({pcMatchSet})                                                                                                 // Decode the instruction to be executed
""", "pcMatchSet", pcMatchSetArray.dataRegisterName()));

      if (compressInstructions)                                                                                         // Compress instructions
       {if  (!compressInstructionLabels)                                                                                // Compress by writing all labels against the first instance of an instruction
         {for (InstructionMatches.Match m : instructionMatches.sequence)                                                // Each block of identical instructions
           {final String v = m.first().formatVerilogCode(m.verilog);
            put(indent + m.labels() + v);
           }
         }
        else                                                                                                            // Compress each block to a single sequential instruction and map pc at head of case statement accordingly
         {for (InstructionMatches.Match m : instructionMatches.sequence)                                                // Each block of identical instructions
           {final String v = m.first().formatVerilogCode(m.verilog);
            put(indent + f("%4d", m.block) + v);
           }
         }
       }
      else                                                                                                              // Write instructions without compression
       {for (I i : program().code)                                                                                      // Each identical instruction
         {compiling(i);
          final String v = i.formatVerilogCode(i.interiorVerilog());
          put(indent + f("%4d", i.instructionNumber) + v);
         }
       }
      countInstructionSets = instructionMatches.matches.size();                                                         // Instruction set size

      /* Execute default*/put("""
      default: begin
`ifndef SYNTHESIS
        $fclose(traceFile);                                                                                             // Close trace file
        $finish(0);
`endif
      end
    endcase
  end
""");

      /*Clear registers*/put(substitute("""

  initial begin                                                                                                         // Clear registers
    pc           = 0;
"""));

      /*Open trace file*/put(substitute("""

`ifndef SYNTHESIS
    traceFile = $fopen("{traceFile}", "w");                                                                             // Clear the trace file
    if (traceFile == 0) begin
      $display("ERROR: Could not open file '{traceFile}' for writing.");
      $finish;
    end
    traceFile = $fopen("{traceFile}", "a");                                                                             // Start appending to the emptied trace file
    if (traceFile == 0) begin
      $display("ERROR: Could not open file '{traceFile}' for appending.");
      $finish;
    end
`endif
  end
""", "traceFile", traceFile));

      for(Memory                 m : memories())                put(dumpVerilogMemoryInDecimal(m));                     // Dump memories in Verilog
      for(DumpLocations.Location d : dumpLocations().locations) put(d.define());                                        // Locations in program that have requested dumps

      put(dumpVerilogVariables());                                                                                      // Task to write all the variables in the program
      /*End*/put("""
endmodule
""");

      for(VerilogArrays.Array    a : verilogArrays.arrays())    put(a.module());                                        // Write memory module definitions for read only arrays
      for(Memory                 m : memories())                put(m.memoryModule());                                  // Memory modules

      try (out) {} catch(Exception e) {stop(e, fullTraceBack(e));}                                                      // Close output file
      instructionSets = countInstructionSets;                                                                           // Finalize instruction set size
     }

//D2 Dumps                                                                                                              // Dump memory, variables, registers

    String dumpVerilogMemoryInDecimal (Memory M)                                                                        // Dump memory in decimal
     {final String h = substitute("""

  task {dumpVerilogMemoryInDecimalName};                                                                                // Dump Verilog memories in decimal
    reg[31:0] i;
    reg[31:0] I;
    parameter integer N = 10;
    begin
`ifndef SYNTHESIS
""", "dumpVerilogMemoryInDecimalName", M.dumpVerilogMemoryInDecimalName());

      final String m = substitute("""
      $fwrite(traceFile, "Memory {memoryId}{n}\\n");
""", "memoryId", M.i(), "n", M.nameSp());

      final String t = substitute("""
      $fwrite(traceFile, "         ");
      for (i = 0; i < N; i = i + 1)   $fwrite(traceFile, "%4d ", i);
                                      $fwrite(traceFile, "\\n");

      for (i = 0; i < {size}; i = i + 1)
      begin
        if (i % N == 0)               $fwrite(traceFile, "%08d ", i);

        I = {n}.memory[i];

        if (I != 0)                   $fwrite(traceFile, "%4d ", I);
        else                          $fwrite(traceFile, "     ");

        if ((i + 1) % N == 0)         $fwrite(traceFile, "\\n");
      end

      if ({size} % N != 0) $fwrite(traceFile, "\\n");
      $fflush(traceFile);

    //$fwrite(traceFile, "      read0Int = %8d\\n", {n}_read0Int);                                                      // Different behavior in Java and Verilog - in Verilog continuously assigned whatever is indexed by readWriteIndex, in Java just the last update
      $fwrite(traceFile, "      read1Int = %8d\\n", {n}_read1Int);
      $fwrite(traceFile, "      read2Int = %8d\\n", {n}_read2Int);
      $fwrite(traceFile, "      writeInt = %8d\\n", {n}_writeInt);
      $fwrite(traceFile, "readWriteIndex = %8d\\n", {n}_readWriteIndex);
      $fwrite(traceFile, "writeIntEnable = %8d\\n", {n}_writeIntEnable ? 1 : 0);

`endif
    end
  endtask
""", "n", M.n(), "size", ""+M.size());

      return h + m + t;
     }

    void createFastInts ()                                                                                              // Create an array of integers to represent any fast integers used by the program
     {put(s("""
  integer fastInts_i;                                                                                                   // Declare index for fast integers
  reg[31:0] fastInts[{n}];                                                                                              // Declare fast integers
  initial begin                                                                                                         // Initialize fast ints
    for (fastInts_i = 0; fastInts_i < {n}; fastInts_i = fastInts_i + 1) fastInts[fastInts_i] = 0;
  end
""",
"n", ""+nextFastIntId));
     }

//D2 Instruction Matching                                                                                               // Classify instructions into blocks of identical instructions and then compressing out the duplicates to reduce code size

    class InstructionMatches                                                                                            // Matching set of instructions
     {final TreeMap<String,  Match> matches  = new TreeMap<>();                                                         // Matches by Verilog
      final TreeMap<Integer, Match> inMatch  = new TreeMap<>();                                                         // Matches by instruction number
      final Stack           <Match> sequence = new Stack  <>();                                                         // Sequence of matches

      class Match                                                                                                       // Matching set of instructions
       {final String   verilog;                                                                                         // Interior Verilog for this match
        final int        block = sequence.size();                                                                       // Match number in sequence
        final Stack<I> matches = new Stack<I>();                                                                        // Instructions in this set of identical instructions

        Match (String Verilog, I I) {verilog = Verilog; sequence.push(this); matches.push(I);}                          // Create a new match set and add it to the existing matching instructions

        void push (I I) {matches.push(I);}                                                                              // Add another instruction to the match set
        int  size ()    {return matches.size();}                                                                        // Number of instructions in the match set
        I   first ()    {return matches.size() == 0 ? null : matches.firstElement();}                                   // First instruction in match set

        String labels ()                                                                                                // Instruction numbers formatted as a comma separated list for attachment to the always case statement
         {final StringJoiner j = new StringJoiner(", ");
          for (I i : matches) j.add(""+i.instructionNumber);
          return ""+j;
         }
       } // Match

      void add (I I)                                                                                                    // Add an instruction
       {final String v = I.interiorVerilog();
        if (matches.containsKey(v))                                                                                     // Add to an existing set of matches
         {final Match m = matches.get(v);
          m.push(I);
          inMatch.put(I.instructionNumber, m);
         }
        else                                                                                                            // Create a new set of matches
         {final Match m = new Match(v, I);
          matches.put(v, m);
          inMatch.put(I.instructionNumber, m);
         }
       }

      Match firstMatch (I I)                                                                                            // Is this instruction the first of a match block of equivalent instructions
       {final Match m = inMatch.get(I.instructionNumber);
        return m.matches.firstElement() == I ? m : null;
       }

      TreeMap<Integer,Integer> pcMatchSet ()                                                                            // Match instructions to sets of equivalent instructions
       {final TreeMap<Integer,Integer> M = new TreeMap<>();                                                             // Instruction number to class of equivalent instructions
        for (Match m : sequence) for (I i : m.matches) M.put(i.instructionNumber, m.block);                             // Instruction to matching instructions block number
        return M;
       }
     } // InstructionMatches

    void printInstructionLocations ()                                                                                   // Print the location of each instruction
     {final String f = verilogTestFolder.file("InstructionLocations").txt$();                                           // Instruction to location listing file


      try
       (final BufferedWriter out = Files.newBufferedWriter(Path.of(f)))                                                 // Java's ghastly way of opening files
       {for (I i : code) out.write("-"+i.instructionNumber+"\n"+i.traceBack+"\n");                                      // Each instruction
       }
      catch(Exception e) {stop(e, fullTraceBack(e));}                                                                   // Close output file
     }

//D2 Silicon compiler                                                                                                   // Create driving python to compile the Verilog code using silicon compiler

    String generateSiliconCompiler ()                                                                                   // Python code to drive silicon compiler
     {final StringBuilder s = new StringBuilder();                                                                      // Generated code
      final StringBuilder b = new StringBuilder();                                                                      // Black boxes
      final FileNames     t = verilogTestFolder;

      for (FileNames x : blackBoxes) b.append("    macros.add_file(\""+x.minus(verilogTestFolder).v$()+"\")\n");        // Black box Verilog files relative to input file

      s.append(substitute("""
#!/usr/bin/env python3
import sys
from siliconcompiler         import ASIC, Design
from siliconcompiler.tools.yosys import YosysStdCellLibrary
from siliconcompiler.targets import skywater130_demo

def gen(module):
  design = Design     (module)                                                                                          # Silicon compiler work flow driver
  design.set_topmodule(f"{module}", fileset="rtl")                                                                      # Name the top module
  design.add_file     (f"{v}",      fileset="rtl")                                                                      # Verilog
  design.add_define   ("SYNTHESIS", fileset="rtl")                                                                      # Set a macro variable to differentiate between testing using icarus Verilog and synthesizing with silicon compiler

  macros = YosysStdCellLibrary()
  macros.set_name("{n}_macros")
  macros.set_dataroot("local", __file__)
  macros.add_asic_pdk("skywater130")

# Physical view for place-and-route
  with macros.active_dataroot("local"), macros.active_fileset("models.physical"):
    macros.add_file("{l}")                                                                                              # Add lef file
    macros.add_file("{g}")                                                                                              # Add gds file
    macros.add_asic_aprfileset()

# Blackbox stubs for synthesis
  with macros.active_dataroot("local"), macros.active_fileset("models.blackbox"):
{b}  macros.add_yosys_blackbox_fileset("models.blackbox")

  project = ASIC(design)                                                                                                # Create a specific ASIC design
  project.add_fileset(["rtl"])                                                                                          # Source files
  skywater130_demo(project)                                                                                             # Technology

  project.add_asiclib(macros)
  project.constraint.area.set_diearea_rectangle({dx}, {dy}, coremargin=1)                                               # Area constraints

  project.logger.setLevel("WARNING")                                                                                    # "DEBUG" or "INFO" (the default) "WARNING", "ERROR"
  project.check_manifest()                                                                                              # Check set up
  project.run()                                                                                                         # Run asic flow
  project.summary()                                                                                                     # Summarize results

if __name__ == "__main__":
    gen(sys.argv[1] if len(sys.argv) > 1 else "{n}")
""", "lef", t.lef$(), "v", t.v(), "g", t.gds(), "l", t.lef(), "n", name, "b", ""+b,
"dx", ""+scDieAreaX, "dy", ""+scDieAreaY));

      return writeFile(t.py$(), s);
     }

    void lef ()                                                                                                         // Generate LEF macros in one file
     {final Lef l = new Lef();
      for(VerilogArrays.Array a : verilogArrays().arrays()) l.new ArrayLef(a.arrayName());                              // Lef for each array
      for(Memory              m : memories())               l.new MemoryLef(m.m());                                     // Lef for each memory
      l.write(verilogTestFolder.lef$());
     }

    void gds ()                                                                                                         // Generate gds blocks pretending to be the designs for the black boxes
     {final Gds g = new Gds(verilogTestFolder.gds$());
      for(VerilogArrays.Array a : verilogArrays.arrays()) g.rectangle(a.arrayName(), 100, 200, 68, 20);                 // Gds block for each  array - non functional just to allow silicon compiler to complete
      for(Memory              m : memories())             g.rectangle(m.m(),         100, 100, 68, 20);                 // Gds block for each memory - non functional just to allow silicon compiler to complete
      g.close();
     }

//D2 Yosys                                                                                                              // Generate Yosys commands

    String generateYosys ()                                                                                             // Tcl to drive Yosys
     {final StringBuilder s = new StringBuilder();                                                                      // Generated code
      s.append(substitute("""
read_verilog -sv -D SYNTHESIS {n}.v                                                                                     # Yosys code to confirm the Verilog can be synthesised
hierarchy -top {n}
proc
check
""", "n", name));

      return writeFile(verilogTestFolder.ys$(), s);
     }
   } // GenerateVerilog

//D2 Dump Verilog                                                                                                       // Dump the state of the Verilog implementation of the bit machine into the trace file for comparison with the equivalent state of the Java implementation of the bit machine

  String dumpVerilog ()                                                                                                 // Dump Verilog memory and variables
   {final StringBuilder s = new StringBuilder();
    s.append(dumpVerilogMemories());                                                                                    // Dump memories
    s.append(dumpVerilogVariablesName()+"(); ");                                                                        // Dump variables
    return ""+s;
   }

  String removeTracing (String V)                                                                                       // Remove tracing if necessary
   {return suppressInstructionTracing ? V.replaceAll("(?s)\\$fdisplay.*?;", "")
                                         .replaceAll("(?s)\\$fflush.*?;"  , "") : V;
   }

  String dumpVerilogMemories ()                                                                                         // Dump Verilog memories
   {final StringBuilder s = new StringBuilder();
    for(Memory m : memories()) s.append(m.dumpVerilog()+" ");
    return ""+s;
   }

  String dumpVerilogVariablesName () {return "dumpVerilogVariables";}                                                   // Name of the Verilog method to dump all the variables to the trace file
  String dumpVerilogVariables ()                                                                                        // Dump the value of the integer and boolean variables to the Verilog trace file
   {final FileNames includeFile = verilogTestIncludesFolder.file("variables");                                          // Put the dump code into a file that can be switched in and out by the preprocessor.  ifdef preprocessor statements fail if there are too many intervening statements before the closing endif
    final StringBuilder       s = new StringBuilder();
    s.append(substitute("""

  task automatic {name} ();                                                                                             // Dump variables
    begin
`ifndef SYNTHESIS
   `include "{includeFile}"
    $fflush(traceFile);
`endif
    end
  endtask
""", "name", dumpVerilogVariablesName(), "includeFile", includeFile.minus(verilogTestFolder).v$()));

    final StringBuilder v = new StringBuilder();                                                                        // Dump each variable
    for(Int i : ints)                                                                                                   // Dump integers
     {if (i.name != null) v.append(substitute("""
      $fdisplay(traceFile, "Int  %8d ==    %s%8d {name}", {id}, "{f}", {v});
""", "name", i.name, "id", ""+i.id, "v", intMemory(i), "f", i.fast ? "*" : " "));
      else v.append(substitute("""
      $fdisplay(traceFile, "Int  %8d ==    %s%8d",        {id}, "{f}", {v});
""",                 "id", ""+i.id, "v", intMemory(i), "f", i.fast ? "*" : " "));
     }

    for(Bit b : bits)                                                                                                   // Dump booleans
     {if (b.nd) continue;                                                                                               // Omit bools that were created as a result of testing the validity of an Int because the Verilog code does not retain this information
      if (b.name != null) v.append(substitute("""
      $fdisplay(traceFile, "Bit  %8d ==    %8d {name}", {id}, {v});
""", "name", b.name, "id", ""+b.id, "v", bitMemory().memory(b.id)));
      else v.append(substitute("""
      $fdisplay(traceFile, "Bit  %8d ==    %8d",        {id}, {v});
""",                 "id", ""+b.id, "v", bitMemory().memory(b.id)));
     }

    writeFile(includeFile.v$(), "`ifndef SYNTHESIS\n"+v+"`endif\n");
    return ""+s;
   }

  String intMemory (Int I) {return I.fast ? "fastInts["+I.fastId+"]" : intMemory().memory(I.id);}                       // Name of a memory location holding an integer

//D2 Verilog Arrays                                                                                                     // Define arrays in Verilog to match this used in Java

  class VerilogArrays                                                                                                   // Define arrays in Verilog to match this used in Java
   {final TreeMap<String, Array> arrays = new TreeMap<>();                                                              // Arrays defined by name - same name assumes same content

    Collection<Array> arrays () {return arrays.values();}                                                               // The arrays being defined

    class Array                                                                                                         // Matching set of instructions
     {final String       name;                                                                                          // Name of the array
      final int          size;                                                                                          // Size of the array
      final int []      array;                                                                                          // Array to map inputs to outputs
      final boolean pcIndexed;                                                                                          // Indexed by the program counter if true else by a generated register associated with the array. Non pc indexed arrays are only used in tests
      final int           max;                                                                                          // The index of the maximum element in the array

      Array (String Name, int[]Array)                                                                                   // Create a new array possibly indexed by the program counter else a generated register
       {name = Name; pcIndexed = false; array = Array; size = Array.length;
        arrays.put(name, this);
        max = max(array);
       }

      Array (String Name, TreeMap<Integer,Integer> map)                                                                 // Define a Verilog array from a Java tree map
       {size = codeSize();
        name  = Name;
        array = new int[size];
        Arrays.fill(array, 0);
        for (Integer i : map.keySet()) array[i] = map.get(i);
        arrays.put(name, this);
        pcIndexed = true;
        max = max(array);
       }

      String indexRegisterName () {return pcIndexed ? "pc" : intMemory().read1Int();}                                   // Name of the integer register used to index the array.
      String  dataRegisterName () {return "arrayData_" + name;}                                                         // Name of the register to contain the result from the indexed location in the array
      String         arrayName () {return "array_"      +name;}                                                         // Name of this array
      String      indexVarName () {return "index_array_"+name;}                                                         // Index name for clearing this array

      int max (int[]A) {int m = 0; for (int i = 1; i < A.length; i++) if (A[i] > A[m]) m = i; return m;}                // The index of the maximum element in the array

      String connectModule ()                                                                                           // Connect the main module to the array module
       {if (!pcIndexed) return substitute("""
  reg[31:0] {dr};                                                                                                       // Array data register
  {name} {name} (.clk0(clock), .addr0({ir}), .dout0({dr}));                                                             // Connect to array
""", "dr", dataRegisterName(), "ir", indexRegisterName(), "name", arrayName());

        else return substitute("""
  reg[31:0] {dr};                                                                                                       // Define array data register
  {name} {name} (.clk0(clock), .addr0(pc), .dout0({dr}));                                                               // Connect to module providing array
""", "dr", dataRegisterName(),  "name", arrayName());
       }

      void writeInHex ()                                                                                                // Write the array to a file in hexadecimal
       {final StringBuilder s = new StringBuilder();
        for(int i = 0; i < array.length; ++i) s.append(f("%8x\n", array[i]));
        writeFile(verilogTestIncludesFolder.file(name).v$(), s);
       }

      String module ()                                                                                                  // Create a Verilog module to represent a memory
       {writeInHex();                                                                                                   // Write hex representation of array
        final StringBuilder s = new StringBuilder();
        s.append(substitute("""
(* blackbox *) module {array}                                                                                           // Memory module definitions for asynchronous read only memory
 (input  wire      clk0,
  input  reg[31:0] addr0,
  output reg[31:0] dout0);
`ifdef __ICARUS__
  reg[31:0] memory [0:{size}];
  initial $readmemh("{file}", memory, 0, {size});
  assign dout0 = memory[addr0];                                                                                         // Assume that the value can be retrieved from memory and used in a computation all within one clock cycle.
`endif
endmodule
""",
"name",  name,        "file", verilogTestIncludesFolder.file(name).minus(verilogTestFolder).v$(),
"array", arrayName(), "size", ""+(array.length-1)));

        final FileNames f = blackBoxFolder.file(name);
        writeFile(f.v$(), ""+s);
        blackBoxes.push(f);

        return "\n`ifndef SYNTHESIS\n"+s+"`endif\n";
       }

//D2 OpenRAM                                                                                                            // Generate OpenRAM versions of each array

      void openRam ()                                                                                                   // Generate OpenRAM read only memory representing array
       {say("YYYY", array.length);
        new Rom(array).generateRom(name, verilogTestFolder);
       }
     } // Array
   } // VerilogArrays

//D1 Locking                                                                                                            // Methods for locking area of memory

  void      getLock (Memory Memory, Int Area) {zz(); Memory. getLockInstruction(Area);}                                 // Create an instruction to get a lock for a transaction against the specified memory
  void     freeLock (Memory Memory, Int Area) {zz(); Memory.freeLockInstruction(Area);}                                 // Create an instruction to get a lock for a transaction against the specified memory

  void freeAllLocks (Memory Memory)           {zz(); Memory.freeAllLocksInstruction();}                                 // Create an instruction to free all the locks held by a transaction
  void freeAllLocksExcept (Memory Memory, Int...Areas) {zz(); Memory.freeAllLocksExceptInstruction(Areas);}             // Create an instruction to free all the locks held by a transaction

  String printLocks (Memory Memory)           {zz(); return Memory.printLocks();}                                       // Print the locks

  Memory.Locks.Lock      lockDetails (Memory Memory, int Area) {zz(); return Memory.locks.locks.get(Area);}             // Get details of a lock in the specified memory
  void checkAllLocksHaveBeenReleased (Memory Memory)           {zz(); Memory.checkAllLocksHaveBeenReleased();}          // Confirm that all locks have been released unless this is a sub program

  void      getLock (Int Area) {zz(); program(). getLock(mainMemory, Area);}                                            // Create an instruction to get a lock for a transaction against the specified memory
  void     freeLock (Int Area) {zz(); program().freeLock(mainMemory, Area);}                                            // Create an instruction to get a lock for a transaction against the specified memory

  boolean  isLocked (int Area) {zz(); return program().lockDetails( mainMemory, Area) != null;}                         // Check that a lock exists in the specified memory
  void freeAllLocks ()         {zz();        program().freeAllLocks(mainMemory);}                                       // Create an instruction to free all the locks held by a transaction
  void freeAllLocksExcept (Int...Areas) {zz(); program().freeAllLocksExcept(mainMemory, Areas);}                        // Create an instruction to free all the locks held by a transaction except for the specified ones

  String printLocks ()         {zz(); return program().printLocks(  mainMemory);}                                       // Print the locks
  int    countLocks ()         {zz(); return program().mainMemory.locks.size();}                                        // Print the locks

  Memory.Locks.Lock      lockDetails (int Area) {zz(); return program().lockDetails(mainMemory, Area);}                 // Get details of a lock in the specified memory
  void checkAllLocksHaveBeenReleased ()         {zz(); program().checkAllLocksHaveBeenReleased(mainMemory);}            // Confirm that all locks have been released unless this is a sub program

  static abstract class AddressToArea   {                   abstract int addressToArea(int a);   abstract Int addressToArea(Int a);}                            // Translate an address in memory to an area of memory to be locked
  static AddressToArea addressToZero () {return new AddressToArea() {int addressToArea(int a) {return 0;} Int addressToArea(Int a) {return a.dup().set(0);}};}  // Area is always zero
  static AddressToArea addressToOne  () {return new AddressToArea() {int addressToArea(int a) {return a;} Int addressToArea(Int a) {return a;             }};}  // Area is always same as address

//D1 Remote execution                                                                                                   // Methods to enable remote execution of delayed mode code

  abstract class RemoteExecution                                                                                        // Isolate code to be executed remotely
   {final Int area;                                                                                                     // Memory covered by the
    final Stack<Computable>  inParameters = new Stack<>();                                                              // Input data fields
    final Stack<Computable> outParameters = new Stack<>();                                                              // Output data fields
    final String                traceBack = traceBack();                                                                // Record location of requested remote execution
    int start;                                                                                                          // Start execution at this instruction
    int finish;                                                                                                         // Finish execution when this instruction is reached

    RemoteExecution (Int Area, Computable[]In, Computable...Out) {this(Area, true, In, Out);}                           // Execute the code in method "body" on the specified "area" of memory after copying the variables named in "in" from the local variables to the target server. When the computation is complete copy the resulting "out" variables back into the local variables.  The lock on the memory area is retained

    RemoteExecution (Int Area, boolean Keep, Computable[]In, Computable...Out)                                          // Execute the code in method "body" on the specified "area" of memory after copying the variables named in "in" from the local variables to the target server. When the computation is complete copy the resulting "out" variables back into the local variables.
     {final RemoteExecution r = inRemoteExecution();
      area = Area;                                                                                                      // Record the variable describing the memory area and hence the server required by this remote execution
      if (r != null) {remoteExecutionBody(); return;}                                                                   // Already executing remotely so continue safe in the knowledge that if an access is made outside the memory area it will be detected and prevented

      program().inRemoteExecution = this;                                                                               // Transfer parameters to server, execute the code there and return the results
      for(int c = 0; c < In.length;  ++c) if (In [c] == null) stopIn("Null input parameter provided for remote execution at position:", c);
      for(int c = 0; c < Out.length; ++c) if (Out[c] == null) stopIn("Null output parameter provided for remote execution at position:", c);
      Collections.addAll(inParameters,  In);
      Collections.addAll(outParameters, Out);

      new IfClient()                                                                                                    // Code marked for remote execution is not executed on the client but on the server. The instruction sequence must be identical on both client and server
       {void Then()                                                                                                     // Client mode,
         {getLock(Area);                                                                                                // Show that the memory area is in use by this transaction
          new I()
           {void a()
             {final int a = Area.i(), l = numberOfServers();
              if (a <  0) stopIn("Referenced area of memory cannot be negative, area:", a);
              if (a >= l) stopIn("Referenced area of memory has not been mapped, area:", a, "limit:", l);
              final UnixDomainServer u = unixDomainServers()[a];                                                        // The server to be used for this area of memory
              unpackResponse(u.writeMessageToSocketAndReadResponse(packRequest()));
             }
            boolean trace() {return false;}
           };
          if (!Keep) freeLock(Area);                                                                                    // Free the lock on the memory if requested
         }
        void Else()                                                                                                     // Execution of code either locally or remotely on the associated server.  The server decodes the instructions to be executed by peeking at the message and then hands control to this block of code
         {start = code.size();                                                                                          // Location of start instruction
          new IfServer()
           {void Then()                                                                                                 // Server mode
             {new I()
               {void a()
                 {currentServerInputMessage().position(0);
                  unpackRequest(currentServerInputMessage());                                                           // Unpack request and set local variables to match
                 }
                boolean trace() {return false;}
               };
             }
           };
          remoteExecutionBody();                                                                                        // Instructions to be executed
          new IfServer()
           {void Then()
             {new I()
               {void a()
                 {program().currentServerExputMessage = packResponse();                                                 // Pack server response and send it back to the client
                 }
                boolean trace() {return false;}
               };
             }
           };
          finish = code.size();                                                                                         // Location of finish instruction
         }
       };
      program().inRemoteExecution = null;
     }
    abstract void remoteExecutionBody ();                                                                               // Instructions to be executed

    void pack (ByteBuffer Buffer, Stack<Computable> Parameters, boolean Instructions)                                   // Pack data into a buffer ready to be sent to the server or client
     {final ByteBuffer X = Buffer;
      X.putInt(0);                                                                                                      // Reserve length field
      if (Instructions) {X.putInt(start); X.putInt(finish);}                                                            // Range of instructions to be executed if requested

      for (Computable c : Parameters)                                                                                   // Load each parameter
       {switch (c)
         {case Bit        B -> {X.putInt(B.b() ? 1 : 0);}
          case Int        I -> {X.putInt(I.i());}
          case Bint       C -> {X.putInt(C.b.i ? 1 : 0); if (C.b.i) X.putInt(C.ii());}                                  // Send the associated integer only if it is valid
          case Memory.Ref M ->                                                                                          // Send the memory base only for non zero base memory references
           {if (!M.zeroBase) X.putInt(M.base.i());
            else stopIn("Cannot pack zero reference memory base defined at:", M.traceBack, "\n=====\n");
           }
          case UiVar V -> {final Int i = new Int("index");                                                         // A wide unsigned integer
                                for (int j = 0; j < V.size; ++j) X.putInt(V.get(i.set(j)).i());}                        // A wide unsigned integer
          default           ->  stop("Unsupported computable type: "+c);
         }
       }
      X.putInt(0, X.position());                                                                                        // Insert length field at front
      X.flip();                                                                                                         // Prepare buffer for writing into the socket
     }

    ByteBuffer packRequest ()                                                                                           // Pack a request for execution and send it to the server
     {final ByteBuffer b = ByteBuffer.allocate(remoteExecutionBufferSize);
      pack(b, inParameters, true);
      return b;
     }

    ByteBuffer packResponse ()                                                                                          // Pack the response from the server and send it back to the client
     {final ByteBuffer b = ByteBuffer.allocate(remoteExecutionBufferSize);
      pack(b, outParameters, false);
      return b;
     }                                                                                                                  // Format the request and end it to the server

    void unpack (ByteBuffer Buffer, Stack<Computable> In, Stack<Computable> Out, boolean Instructions)                  // Unpack request optionally receiving instruction range as well
     {final ByteBuffer X = Buffer;
      X.getInt();                                                                                                       // Skip length
      if (Instructions) {start  = X.getInt(); finish = X.getInt();}                                                     // Optionally get instruction range

      if (Instructions && !suppressResetOnUnpack) initializeJavaVars();                                                 // Reset non constants on the servers before unpacking so that values cannot persist from one remote execution to another. This safety check will not be performed in silicon or indeed frequently in Java, as it takes time to perform while usually only confirming that this action is not needed.

      if (X.position() < X.limit())                                                                                     // Data exists in the buffer so unpack it
       {for (Computable c : Instructions ? In : Out)
         {switch (c)
           {case Bit  B -> {final Bit b = bits.elementAt(B.id);   b.i = X.getInt() > 0; b.v = true;}
            case Int  I -> {final Int i = ints.elementAt(I.id);   i.i = X.getInt();     i.v = true;}
            case Bint C -> {final int valid = X.getInt();                                                               // Get the associated integer only if it is valid
                            final Bit b = bits.elementAt(C.b.id); b.i = valid != 0;     b.v = true;
                            final Int i = ints.elementAt(C.i.id); if   (valid != 0)    {i.v = true; i.i = X.getInt();}
                           }
            case Memory.Ref M -> {final Int i = ints.elementAt(M.base.id); i.v = true; i.i = X.getInt();}
            case UiVar V -> {final Int i = new Int("index");                                                       // A wide unsigned integer
                                  final Int v = new Int("value");
                                  for (int j = 0; j < V.size; ++j) V.put(i.set(j), v.set(X.getInt())); V.v = true;
                                 }
            default -> stop("Unknown computable type: "+c);
           }
         }
       }

      if (Instructions)                                                                                                 // Unpacking on the server just before executing the remote execution request
       {for (Computable c : Out)                                                                                        // Computables that are output are cleared to ensure that their values computed in previous remote executions do not become inadvertent defaults for their values in this remote execution
         {switch (c)
           {case Bit        B -> {B.v = false; B.areas = 0;}
            case Int        I -> {I.v = false; I.areas = 0;}
            case Bint       C -> {C.b.v = true; C.b.i = false; C.i.v = false; C.i.i = -1; C.b.areas = C.i.areas = 0;}   // Explicitly set the bit integer as invalid
            case Memory.Ref M -> {stopIn("Cannot return a memory base from remote memory");}                            // Each node is self contained and does not know about the contents of other nodes
            case UiVar V -> {V.v = false; V.areas = 0;}                                                            // Mark an output key as invalid
            default -> stop("Unknown computable type: "+c);
           }
         }
       }

      if (!Instructions && !suppressAreaToVarChecks && area.i() < Long.SIZE)                                            // Mark variables on the client as containing data that came from this area as long as the area is with the scope of such checks
       {final int a = area.i();
        for (Computable c : Out)
         {switch (c)
           {case Bit        B -> {B.areas   = setBit(B.areas, a);}
            case Int        I -> {I.areas   = setBit(I.areas, a);}
            case Bint       C -> {C.b.areas = setBit(C.b.areas, a); C.i.areas = setBit(C.i.areas, a);}
            case Memory.Ref M -> {}                                                                                     // Memory references are not returned to prevent modes from storing information about the internal state of other nodes
            case UiVar V -> {V.areas   = setBit(V.areas, a);}
            default -> stop("Unknown computable type: "+c);
           }
          if (!areaToVar.containsKey(a)) areaToVar.put(a, new TreeSet<Computable>());                                   // Create the set of computables associated with this area if needed
          final TreeSet<Computable> v = areaToVar.get(a);                                                               // Set of computables associated with this area
          v.add(c);
         }
       }
     }

    void  unpackRequest (ByteBuffer B) {unpack(B, inParameters, outParameters, true);}                                  // Unpack request and execute the decoded instruction range
    void unpackResponse (ByteBuffer B) {unpack(B, inParameters, outParameters, false);}                                 // Unpack response into local program which can now proceed executing as if the remote code had just been executed inline

    enum Modes                                                                                                          // Names for the execution modes of a delayed mode program
     {Local,                                                                                                            // Execution is confined to one process in which all instructions are executed as a single program
      Client,                                                                                                           // Like "Local" execution except remotely executable code is executed in a remote server process when requested by this client.  The parameters for a remote call are those of the only declared constructor of the remotely executable class. The results are returned in a message matching the fields declared in the remotely executable class. Parameters and fields must be restricted to types of "Bit", "Int", "Bint" and be declared final
      Server                                                                                                            // Server mode executes remotely executable code on behalf of clients. The server waits for a request, unpacks the parameters into the corresponding variables, executes the instructions generated by the "RemoteExecution.body" method and then sends a response back containing the execution results to be loaded into the fields declared in the remotely executable class.
     };
    public String toString() {return f("%4d first,  %4d last\n", start, finish);}                                       // Print the instruction locations
   } // RemoteExecution

  void invalidateComputables (Int PrimaryArea)                                                                          // Invalidate all the computables whose values depend on the data held in a specified primary area of memory
   {final int                        primaryArea = PrimaryArea.i();                                                     // The specified primary area that is being invalidated
    final TreeSet<Computable> primaryComputables = areaToVar.get(primaryArea);                                          // All computables directly associated with the primary area

    class RemoveDependentAreas                                                                                          // Remove the computable from any related areas
     {RemoveDependentAreas(long Areas, Computable c)
       {Areas = clrBit(Areas, primaryArea);                                                                             // Removing the primary area is handled by the caller after it has processed all of its entries
        for(int i = 0; i < Long.SIZE && Areas != 0; ++i)                                                                // Each area associated with the computable being invalidated
         {final int a = Long.numberOfLeadingZeros(Areas);                                                               // First set bit indicating the first related area
          Areas = clrBit(Areas, a);                                                                                     // Remove first set bit

          final TreeSet<Computable> v = areaToVar.get(a);                                                               // Set of computables dependent on area related to the specified computable
          if (v != null)
           {v.remove(c);                                                                                                // Remove computable from related area
            if (v.isEmpty()) areaToVar.remove(a);                                                                       // Remove related area if now empty
           }
         }
       }
     }

    if (primaryComputables != null)                                                                                     // Valid primary area
     {for (Computable c : primaryComputables)
       {switch (c)                                                                                                      // Each computable in the specified area
         {case Bit  B -> {new RemoveDependentAreas(B.areas,   c);     B.v = false;}                                     // Remove the computable from any other areas on which it is dependent
          case Int  I -> {new RemoveDependentAreas(I.areas,   c);     I.v = false;}
          case Bint C -> {new RemoveDependentAreas(C.b.areas, C.b); C.b.v = true; C.b.i = false;
                          new RemoveDependentAreas(C.i.areas, C.i); C.i.v = false;}
          case Memory.Ref M -> {}
          default -> stop("Unknown computable type: "+c);
         }
       }
     }

    areaToVar.remove(primaryArea);                                                                                      // Remove the originally specified area now that all its computables have been invalidated and removed from their associated areas
   }

//D2 TestResult                                                                                                         // Test result

  class TestResult                                                                                                      // Test execution results
   {final StringBuilder r = new StringBuilder();
    TestResult ()                 {new Itest() {void a() {clearStringBuilder(r);}};}                                    // Clear the test result
    void concat (TestResult T)    {new Itest() {void a() {r.append(T.r);}};}                                            // Append a previous test result
    void append (Object...O)      {new Itest() {void a() {r.append(saySb(O));}};}                                       // Append something to the test result
    void     ok (String Expected) {new Itest() {void a() {Test.ok(""+r, Expected);}};}                                  // Check the test result is as expected
    public String toString ()     {return ""+r;}
   }

//D1 Tests                                                                                                              // Methods useful during testing of byte machine programs

  void testsStartHere () {super.testsStartHere();}                                                                      // Divider between code to be tested and code to drive testing

  static void deleteAllFilesInVerilogTestsFolder () {deleteAllFiles(verilogTestsFolder.folder, 9999);}                  // Delete generated Verilog files created by a prior run of the current test

  void check (StringBuilder G, String E)                                                                                // Test the supplied content against the specified string, then clear the output area ready for the next report
   {new I() {void a() {Test.ok(nws(G), nws(E));} int traces() {return 0;}};
   }

  void Check (StringBuilder G, String E)                                                                                // Test the supplied content against the specified string, print the actual output area contents and stop
   {new I() {void a() {if (!Test.ok(nws(G), nws(E))) stop(G, traceBack);} int traces() {return 0;}};
   }

  static void test_ifThen(boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex))
     {protected void code()
       {final Bit b = new Bit("b", true);
        final Int a = new Int("a").set(1);
        new If (b)
         {void Then() {a.set(2);}
          void Else() {a.set(3);}
         };
        a.ok(2);
        scDieAreaX = 500; scDieAreaY = 400;
        execute();
       }
     };
   }

  static void test_ifThen()
   {          test_ifThen(true);
              test_ifThen(false);
   }

  static void test_ifElse(boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex))
     {protected void code()
       {final Bit b = new Bit("b", true);
        final Int a = new Int("a").set(1);
        new If (b.Flip())
         {void Then() {a.set(2);}
          void Else() {a.set(3);}
         };
        a.ok(3);
        scDieAreaX = 500; scDieAreaY = 400;
        execute();
       }
     };
   }

  static void test_ifElse()
   {          test_ifElse(true);
              test_ifElse(false);
   }

  static void test_forCount(boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex))
     {int i = 0;
      int incI() {return ++i;}
      protected void code()
       {final Int a = new FastInt("a");
        final Int b = new FastInt("b");
        final Int c = new FastInt("b");
        final Int N = new     Int("N", 4);
        new ForCount(N)
         {void body(Int Index)
           {a.inc();
            new ForCount(N, N.Add(N))
             {void body(Int Index2)
               {b.inc();
               }
             };
            c.inc();
           }
         };
        a.ok(N);
        b.ok(N.Mul(N));
        c.ok(N);
        scDieAreaX = 500; scDieAreaY = 400;
        execute();
       }
     };
   }

  static void test_forCount()
   {          test_forCount(true);
              test_forCount(false);
   }

  static void test_For(boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex))
     {protected void code()
       {final Int N = new Int("N", 2);
        new For(N)
         {void body(Int Index, Bit Continue)
           {Continue.set();
            dumpProgramState("AAAA");
           }
         };
        scDieAreaX = 500; scDieAreaY = 400;
        execute();
       }
     };
   }

  static void test_For()
   {          test_For(true);
              test_For(false);
   }

  static void test_programming(boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex))
     {protected void code()
       {final Int i = new Int("i").set(0);
        final Int N = new Int("N", 11);
        new For(N)
         {void body(Int Index, Bit Continue)
           {final Int m = new Int("m");
            final Bit z = new Bit("z");
            m.set(Index.Mod(2));
            z.set(m.eq(0));
            new If (z)
             {void Then() {i.add(Index);}
              void Else() {i.add(1);}
             };
            Continue.set();
            dumpProgramState("AAAA");
           }
         };
        i.ok(35);
        i.valid().ok(true);
        scDieAreaX = 500; scDieAreaY = 400;
        execute();
       }
     };
   }

  static void test_addition(boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex))
     {protected void code()
       {final Int a = new Int("a", 1);
        final Int b = new Int("b", a.Add(2));
        b.Add(1).ok(4).name = "c";
        a.ok(1);
        b.ok(3);
        dumpProgramState("AAAA");
        scDieAreaX = 300; scDieAreaY = 400;
        execute();
       }
     };
   }

  static void test_addition()
   {          test_addition(true);
              test_addition(false);
   }

  static void test_programming()
   {          test_programming(true);
              test_programming(false);
   }

  static void test_clearSet(boolean Ex)
   {sayCurrentTestName();
    final Program  P = new Program(new Build().immediate(Ex))
     {protected void code()
       {final Bit a = new Bit("a").set(true);
        a.ok(true);
        a.clear();       a.ok(false);
        a.clear();       a.ok(false);
        a.set  ();       a.ok(true);
        a.set  ();       a.ok(true);
        a.set  (false);  a.ok(false);
        a.set  (true);   a.ok(true);
        execute();
       }
     };
   }

  static void test_clearSet()
   {          test_clearSet(true);
              test_clearSet(false);
   }

  static void test_andOr(boolean Ex)
   {sayCurrentTestName();
    final Program  P = new Program(new Build().immediate(Ex))
     {protected void code()
       {final Bit Z = new Bit("zero", false);
        final Bit O = new Bit("one",   true);

        final Bit z = new Bit("z").set(Z);
        final Bit o = new Bit("o").set(O);

        z.Or (z).ok(false);
        z.Or (o).ok(true);
        o.Or (z).ok(true);
        o.Or (o).ok(true);

        z.And(z).ok(false);
        z.And(o).ok(false);
        o.And(z).ok(false);
        o.And(o).ok(true);
        final Bit a = new Bit("a", true);
        final Bit b = new Bit("b", false);
        final Bit c = new Bit("c").set(a.dup().or(b).flip().ok(false));
        final Bit d = new Bit("d").set(b.dup().or(a).flip().ok(false));

        execute();
       }
     };
   }

  static void test_andOr()
   {          test_andOr(true);
              test_andOr(false);
   }

  static void test_add(boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex))
     {protected void code()
       {final Int a = new Int("a").set(1);
        final Int b = new Int("b").set(0);
        final Int N = new Int("N", 10);
        final StringBuilder s = new StringBuilder();
        new For(N)
         {void body(Int Index, Bit Continue)
           {dumpProgramState("AAAA");
            b.add(a.dup().inc());
            dumpProgramState("BBBB");
            new I()
             {void   a() {s.append(f("%2d  %2d\n", a.i(), b.i()));}
              int traces() {return 0;}
             };
            Continue.set();
            dumpProgramState("CCCC");
           }
         };
        Check(s, """
 1   2
 1   4
 1   6
 1   8
 1  10
 1  12
 1  14
 1  16
 1  18
 1  20
""");
        execute();
       }
     };
   }

  static void test_add()
   {          test_add(true);
              test_add(false);
   }

  static void test_fibonacci(boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex))
     {protected void code()
       {final Int a = new Int("a").set(0);
        final Int b = new Int("b").set(1);
        final Int c = new Int("c", true);
        final Int N = new Int("N", 10);
        final StringBuilder s = new StringBuilder();
        new For(N)
         {void body(Int Index, Bit Continue)
           {c.set(a);
            c.add(b);
            a.set(b);
            b.set(c);
            new I() {void a() {s.append(""+c.i()+" ");} int traces() {return 0;}};
            Continue.set();
           }
         };
        Check(s, "1 2 3 5 8 13 21 34 55 89");
        scDieAreaX = 500; scDieAreaY = 500;
        execute();
       }
     };
   }

  static void test_fibonacci()
   {          test_fibonacci(true);
              test_fibonacci(false);
   }

  static void test_mod(Boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex))
     {protected void code()
       {final Int a = new Int("a");
        final Bit b = new Bit("b");
        final Int c = new Int("c").set(0);
        final Int N = new Int("N").set(4);
        final StringBuilder s = new StringBuilder();
        new For(N)
         {void body(Int Index, Bit Continue)
           {dumpProgramState("AAAA");
            a.set(Index.Inc()).mod(2);
            dumpProgramState("BBBB");

            new If (b.set(a.ne(0)).flip())
             {void Then() {c.dec();}
              void Else() {c.inc(); c.inc();}
             };
            dumpProgramState("CCCC");
            new I() {void a() {s.append(""+c.i()+" ");} int traces() {return 0;}};
            Continue.set();
           }
         };
        check(s, "2 1 3 2");
//      scDieAreaX = 500; scDieAreaY = 500;
        scDieAreaX = 400; scDieAreaY = 500;
        execute();
       }
     };
   }

  static void test_mod()
   {          test_mod(true);
              test_mod(false);
   }

  static Program test_incremental(boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex))
     {protected void code()
       {final Int a = new Int("a").set(0);
        final StringBuilder s = new StringBuilder();
              a.ok(0);
        a.inc().ok(1);
        a.inc().ok(2);
        a.dec().ok(1);
        scDieAreaX = 300; scDieAreaY = 300;
        execute();
       }
     };
    return P;
   }

  static void test_incremental()
   {sayCurrentTestName();
              test_incremental(true);
              test_incremental(false);
   }

  static void test_remote(boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex))
     {protected void code()
       {final Int a = new Int("a").set(1);
        a.add(2).ok(3);
       }
     };
    final Program Q = new Program(new Build().immediate(Ex).parent(P))
     {protected void code()
       {final Int a = new Int("A").set(1);
        a.ok(1);
        a.add(3).ok(4);
       }
     };
    P.scDieAreaX = 300; P.scDieAreaY = 400;
    P.execute();
    if ( P.immediate()) ok(P.intMemory.size(), 0);
    if ( Q.immediate()) ok(Q.intMemory.size(), 0);
    if (!P.immediate()) ok(P.intMemory.size(), 4);
    if (!Q.immediate()) ok(Q.intMemory.size(), 4);
   }

  static void test_remote()
   {          test_remote(true);
              test_remote(false);
   }

  static void test_variables(boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex).memory(3))
     {protected void code()
       {dumpProgramState("AAAA");
        final Int i = new Int("i", 1);
        final Bit b = new Bit("b", true);
        final Bit o = new Bit("o");
        dumpProgramState("BBBB");
        final Int I = new Int("I", i);
        final Bit B = new Bit("B", b);
        dumpProgramState("CCCC");
        I.add(2).ok(3);
        B.flip();
        dumpProgramState("DDDD");
        scDieAreaX = 300; scDieAreaY = 400;
        execute();
       }
     };
   }

  static void test_variables()
   {test_variables(true);
    test_variables(false);
   }

  static void test_mem(boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex).memory(4))
     {protected void code()
       {final Memory m = mainMemory;
        final Int     N0 = new Int    ("ZERO",  0);
        final Int     N1 = new Int    ("ONE",   1);
        final Int     N2 = new Int    ("TWO",   2);
        final Int     N3 = new Int    ("THREE", 3);
        final FastInt n0 = new FastInt("zero") ; n0.set(N0);
        final FastInt n1 = new FastInt("one")  ; n1.set(N1);
        final FastInt n2 = new FastInt("two")  ; n2.set(N2);
        final FastInt n3 = new FastInt("three"); n3.set(N3);
        n0.ok(0); N0.ok(0);
        n1.ok(1); N1.ok(1);
        n2.ok(2); N2.ok(2);
        n3.ok(3); N3.ok(3);
        m.putInt(N0, n3);
        m.putInt(N1, n2);
        m.putInt(N2, n2);
        m.putInt(N3, n3);

        m.getInt(N0).ok(N3); m.getInt(N0).ok(n3); m.getInt(n0).ok(N3); m.getInt(n0).ok(n3);
        m.getInt(N1).ok(N2); m.getInt(N1).ok(n2); m.getInt(n1).ok(N2); m.getInt(n1).ok(n2);
        m.getInt(N2).ok(N2); m.getInt(N2).ok(n2); m.getInt(n2).ok(N2); m.getInt(n2).ok(n2);
        m.getInt(N3).ok(N3); m.getInt(N3).ok(n3); m.getInt(n3).ok(N3); m.getInt(n3).ok(n3);
        //stop(nws(m.dumpJavaMemoryInDecimal()));
        ok(()->nws(m.dumpJavaMemoryInDecimal()), """
Memory 2 program
            0    1    2    3    4    5    6    7    8    9
00000000    3    2    2    3
      read1Int =        0
      read2Int =        0
      writeInt =        3
readWriteIndex =        3
writeIntEnable =        0
""");

        m.clear();
        m.putInt(n0, N2);
        m.putInt(n1, N3);
        m.putInt(n2, N0);
        m.putInt(n3, N1);
        //stop(nws(m.dumpJavaMemoryInDecimal()));
        ok(()->nws(m.dumpJavaMemoryInDecimal()), """
Memory 2 program
            0    1    2    3    4    5    6    7    8    9
00000000    2    3         1
      read1Int =        0
      read2Int =        0
      writeInt =        1
readWriteIndex =        3
writeIntEnable =        0
""");
        m.getBit(n1, N0).ok(true);
        m.getBit(n1, N1).ok(true);
        m.getBit(n1, N2).ok(false);

        m.getBit(N1, n0).ok(true);
        m.getBit(N1, n1).ok(true);
        m.getBit(N1, n2).ok(false);

        m.getBit(N1, N0).ok(true);
        m.getBit(N1, N1).ok(true);
        m.getBit(N1, N2).ok(false);

        m.clear();
        m.putBit(N1, N0, new Bit().set());
        m.putBit(N1, N1, new Bit().set());
        m.putBit(N1, N2, new Bit().clear());
        m.putBit(N1, N3, new Bit().set());
        m.getInt(N1).ok(11);

        m.clear();
        m.putBit(N1, n0, new Bit().set());
        m.putBit(N1, n1, new Bit().set());
        m.putBit(N1, n2, new Bit().clear());
        m.putBit(N1, n3, new Bit().set());
        m.getInt(N1).ok(11);

        m.clear();
        m.putBit(n1, N0, new Bit().set());
        m.putBit(n1, N1, new Bit().set());
        m.putBit(n1, N2, new Bit().clear());
        m.putBit(n1, N3, new Bit().set());
        m.getInt(n1).ok(11);

        m.clear();
        m.putBit(n1, n0, new Bit().set());
        m.putBit(n1, n1, new Bit().set());
        m.putBit(n1, n2, new Bit().clear());
        m.putBit(n1, n3, new Bit().set());
        m.getInt(n1).ok(11);

        scDieAreaX = 1000; scDieAreaY = 1000;
        execute();
       }
     };
   }

  static void test_mem()
   {test_mem(true);
    test_mem(false);
   }

  static void test_namedMemory(boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex))
     {protected void code()
       {final Memory m = new Memory(2, "test memory name", new Memory.ReadWrite(), null, null);
        final Int a = new Int("a"); a.set(2); m.putInt(One, a);
        dumpProgramState("aaaa");
        scDieAreaX = 500; scDieAreaY = 500;
        execute();
       }
     };
   }

  static void test_namedMemory()
   {test_namedMemory(true);
    test_namedMemory(false);
   }

  static void test_memory(boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex).memory(2))
     {protected void code()
       {final Memory m = mainMemory;
        final Int Z = new Int("Z", 0);
        final Int O = new Int("O", 1);
        final Int T = new Int("T", 2);
        new ForCount(2)
         {void body(Int Index)
           {m.putInt(Z, O);
            m.putInt(O, T);
            m.getInt(Z).ok(1);
            m.getInt(O).ok(2);
            m.getInt(Z).ok(1);
            dumpProgramState("AAAA");
            if (immediate())
             {m.dumpMemory("/tmp/memory/testmemory.txt");
              m.loadMemory("/tmp/memory/testmemory.txt");
             }
            m.getBit(O, Z).ok(false);
            m.getBit(O, O).ok(true );
            m.getBit(O, T).ok(false);
            m.putBit(O, Z, new Bit().set());
            m.getInt (O)         .ok(3);
            dumpProgramState("BBBB");
            m.putBit(new Int(32), new Bit().clear());
            m.getBit(new Int(32)).ok(false);
            m.getBit(new Int(33)).ok(true );
            m.getBit(new Int(34)).ok(false);
            dumpProgramState("CCCC");
            m.putBit(O, new Int(9), new Bit().set());
            m.getBit(O, new Int(9)).ok(true);
           }
         };
        final Int r = new Int(m.getInt(O));
        r.ok(514);
        scDieAreaX = 1000; scDieAreaY = 1000;
        execute();
       }
     };
   }

  static void test_memory()
   {test_memory(true);
    test_memory(false);
   }

  static void test_memoryCopy(boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex).memory(10))
     {protected void code()
       {final Memory     m = mainMemory;
        final Memory.Ref a = m.new Ref(false).setBase(new Int(2));
        final Memory.Ref b = a.step(new Int(4));
        a.putInt(new Int(0), new Int(1));
        a.putInt(new Int(1), new Int(2));
        b.copy(a, 2);
        new I()
         {void a()
           {ok(printMainMemory(), """
Main Memory: 10
   0     0    0    1    2    0    0    1    2    0    0  |
""");
           }
          boolean trace() {return false;}
         };
        execute();
       }
     };
   }

  static void test_memoryCopy()
   {test_memoryCopy(true);
    test_memoryCopy(false);
   }

//  static void test_memoryNegative(boolean Ex)                                                                         // Non negative values simplifies silicon compiler
//   {sayCurrentTestName();
//    final Program P = new Program(new Build().immediate(Ex).memory(8))
//     {protected void code()
//       {final Memory m = mainMemory;
//        new ForCount(2)
//         {void body(Int Index)
//           {m.putInt(Zero, new Int(2));
//            m.putInt(new Int(4), new Int(3));
//            m.getInt(Zero).ok(2);
//            m.getInt(new Int(4)).ok(3);
//           }
//         };
//        execute();
//       }
//     };
//   }
//
//  static void test_memoryNegative()
//   {test_memoryNegative(true);
//    test_memoryNegative(false);
//   }

  static void test_memoryRef(boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex).memory(10))
     {protected void code()
       {final Memory     M = mainMemory;
        final Memory.Ref a = M.new Ref(false);
        final Memory.Ref m = a.step(1);
        final Memory.Ref n = m.step(1);
        a.setBase(new Int(1));
        new ForCount(2)
         {void body(Int Index)
           {m.putInt(Zero, One);

            m.putInt(One, Zero);
            m.putInt(One, new Int(2));

            new If (Index.ez())
             {void Then()
               {//stop(nws(M.dumpJavaMemoryInDecimal()));
                ok(()->nws(M.dumpJavaMemoryInDecimal()), """
Memory 2 program
            0    1    2    3    4    5    6    7    8    9
00000000              1    2
      read1Int =        0
      read2Int =        0
      writeInt =        2
readWriteIndex =        3
writeIntEnable =        0
""");
               }
              void Else()
               {//stop(nws(M.dumpJavaMemoryInDecimal()));
                ok(()->nws(M.dumpJavaMemoryInDecimal()), """
Memory 2 program
            0    1    2    3    4    5    6    7    8    9
00000000              1    2
      read1Int =        0
      read2Int =        0
      writeInt =        2
readWriteIndex =        3
writeIntEnable =        0
""");
               }
             };
            m.getInt(Zero).ok(1);
            m.getInt(One).ok(2);

            m.getBit(new Int(32)).ok(false);
            m.getBit(new Int(33)).ok(true);
            m.putBit(new Int(32), new Bit().set());
            m.putBit(new Int(34), new Bit().set());
            dumpProgramState("AAAA1111");
            m.getInt (new Int( 1)).ok(7);
            dumpProgramState("AAAA2222");
            //stop(nws(M.dumpJavaMemoryInDecimal()));
            ok(()->nws(M.dumpJavaMemoryInDecimal()), """
Memory 2 program
            0    1    2    3    4    5    6    7    8    9
00000000              1    7
      read1Int =        0
      read2Int =        0
      writeInt =        7
readWriteIndex =        3
writeIntEnable =        0
""");

            dumpProgramState("AAAA3333");
            m.putBit(new Int(32), new Bit().clear());
            m.getBit(new Int(32)).ok(false);
            m.getBit(new Int(33)).ok(true );
            m.getBit(new Int(34)).ok(true);
            m.getInt(new Int( 1)).ok(6);
            //stop(nws(M.dumpJavaMemoryInDecimal()));
            ok(()->nws(M.dumpJavaMemoryInDecimal()), """
Memory 2 program
            0    1    2    3    4    5    6    7    8    9
00000000              1    6
      read1Int =        0
      read2Int =        0
      writeInt =        6
readWriteIndex =        3
writeIntEnable =        0
""");
            m.clear(1);
            //stop(nws(M.dumpJavaMemoryInDecimal()));
            ok(()->nws(M.dumpJavaMemoryInDecimal()), """
Memory 2 program
            0    1    2    3    4    5    6    7    8    9
00000000                   6
      read1Int =        0
      read2Int =        0
      writeInt =        0
readWriteIndex =        2
writeIntEnable =        0
""");
            m.copy(n, 1);
            //stop(nws(M.dumpJavaMemoryInDecimal()));
            ok(()->nws(M.dumpJavaMemoryInDecimal()), """
Memory 2 program
            0    1    2    3    4    5    6    7    8    9
00000000              6    6
      read1Int =        0
      read2Int =        0
      writeInt =        6
readWriteIndex =        2
writeIntEnable =        0
""");
            M.clear();
            //stop(nws(M.dumpJavaMemoryInDecimal()));
            ok(()->nws(M.dumpJavaMemoryInDecimal()), """
Memory 2 program
            0    1    2    3    4    5    6    7    8    9
00000000
      read1Int =        0
      read2Int =        0
      writeInt =        0
readWriteIndex =        9
writeIntEnable =        0
""");
           }
         };
        execute();
       }
     };
   }

  static void test_memoryRef()
   {          test_memoryRef(true);
              test_memoryRef(false);
   }

  static void test_verilogArray(boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex).memory(16))
     {protected void code()
       {final int[]array = {1, 3, 5, 2, 4, 6, 7, 8};                                                                    // Array
        final VerilogArrays.Array A = verilogArrays().new Array("verilogArrayData", array);                             // Verilog version of array
        dumpProgramState("AAAA");
        final Int i = new Int("i").set(2);                                                                              // Input
        final Int o = new Int("o");                                                                                     // Output
        final Memory  M = intMemory();
        i.S();                                                                                                          // Load the index of the array element required - the answer shows up in arrayData_array
        new I()
         {void        a() {o.targetInt(array[i.i()]); o.setValid();}                                                    // Load from array
          String      v() {return M.writeInt()+" <= "+A.dataRegisterName()+";";}                                        // Load from array data register and start write cycle
          boolean trace() {return false;}
         };
        o.TW();                                                                                                         // Address output variable and write array element into it
        o.ok(5);
        scDieAreaX = 300; scDieAreaY = 600;
        execute();
       }
     };
   }

  static void test_verilogArray()
   {          test_verilogArray(true);
              test_verilogArray(false);
   }

  static void test_arrayConstant(boolean Ex)
   {sayCurrentTestName();
    final int [] a = {2, 3, 5, 7, 11};
    final Program P = new Program(new Build().immediate(Ex).memory(16))
     {protected void code()
       {final Int i = new Int("i").set(2);
        i.S();
        final String v = new ArrayConstant(a).verilog(intMemory().read1Int(), intMemory().writeInt());
        final Int j = new Int("j");
        new I()
         {void        a() {j.targetInt(a[i.i()]); j.setValid();}
          String      v() {return v;}
          boolean trace() {return false;}
         };
        j.TW();
        j.ok(5);
        scDieAreaX = 300; scDieAreaY = 600;
        execute();
       }
     };
   }

  static void test_arrayConstant()
   {          test_arrayConstant(true);
              test_arrayConstant(false);
   }

  static void test_lastInstructionBase(boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex).memory(8))
     {protected void code()
       {final Int a = new Int(2);
        final Int b = new Int();
        a.ok(2);
        new If (a.eq(1))
         {void Then()
           {b.set(1);
           }
          void Else()
           {b.set(2);
           }
         };
        b.ok(2);
        new If (a.eq(2))
         {void Then()
           {b.set(1);
           }
          void Else()
           {b.set(2);
           }
         };
        b.ok(1);
        execute();
       }
     };
   }

  static void test_lastInstructionBase()
   {test_lastInstructionBase(true);
    test_lastInstructionBase(false);
   }

  static void test_boolean(Boolean Ex)
   {sayCurrentTestName();
    final int N = 8;
    final Program P = new Program(new Build().immediate(Ex))
     {protected void code()
       {final Int a = new Int ("a").set(N/2);
        final StringBuilder s = new StringBuilder();
        new ForCount(N)
         {void body(Int Index)
           {new If (a.eq(Index))
             {void Then() {new I() {void a() {s.append(f("%d     == %d\n", a.i(), Index.i()));} boolean trace() {return false;}};}
              void Else() {new I() {void a() {s.append(f("%d NOT == %d\n", a.i(), Index.i()));} boolean trace() {return false;}};}
             };
            dumpProgramState("AAAA");
            new If (a.ne(Index))
             {void Then() {new I() {void a() {s.append(f("%d     != %d\n", a.i(), Index.i()));} boolean trace() {return false;}};}
              void Else() {new I() {void a() {s.append(f("%d NOT != %d\n", a.i(), Index.i()));} boolean trace() {return false;}};}
             };
            new If (a.lt(Index))
             {void Then() {new I() {void a() {s.append(f("%d     <  %d\n", a.i(), Index.i()));} boolean trace() {return false;}};}
              void Else() {new I() {void a() {s.append(f("%d NOT <  %d\n", a.i(), Index.i()));} boolean trace() {return false;}};}
             };
            new If (a.le(Index))
             {void Then() {new I() {void a() {s.append(f("%d     <= %d\n", a.i(), Index.i()));} boolean trace() {return false;}};}
              void Else() {new I() {void a() {s.append(f("%d NOT <= %d\n", a.i(), Index.i()));} boolean trace() {return false;}};}
             };
            new If (a.gt(Index))
             {void Then() {new I() {void a() {s.append(f("%d     >  %d\n", a.i(), Index.i()));} boolean trace() {return false;}};}
              void Else() {new I() {void a() {s.append(f("%d NOT >  %d\n", a.i(), Index.i()));} boolean trace() {return false;}};}
             };
            new If (a.ge(Index))
             {void Then() {new I() {void a() {s.append(f("%d     >= %d\n", a.i(), Index.i()));} boolean trace() {return false;}};}
              void Else() {new I() {void a() {s.append(f("%d NOT >= %d\n", a.i(), Index.i()));} boolean trace() {return false;}};}
             };
           }
         };
        Check(s, """
4 NOT == 0
4     != 0
4 NOT <  0
4 NOT <= 0
4     >  0
4     >= 0
4 NOT == 1
4     != 1
4 NOT <  1
4 NOT <= 1
4     >  1
4     >= 1
4 NOT == 2
4     != 2
4 NOT <  2
4 NOT <= 2
4     >  2
4     >= 2
4 NOT == 3
4     != 3
4 NOT <  3
4 NOT <= 3
4     >  3
4     >= 3
4     == 4
4 NOT != 4
4 NOT <  4
4     <= 4
4 NOT >  4
4     >= 4
4 NOT == 5
4     != 5
4     <  5
4     <= 5
4 NOT >  5
4 NOT >= 5
4 NOT == 6
4     != 6
4     <  6
4     <= 6
4 NOT >  6
4 NOT >= 6
4 NOT == 7
4     != 7
4     <  7
4     <= 7
4 NOT >  7
4 NOT >= 7
""");
        dumpProgramState("AAAA");
        execute();
       }
     };
   }

  static void test_boolean()
   {          test_boolean(true);
              test_boolean(false);
   }

  static void test_ifInc(Boolean Ex)
   {sayCurrentTestName();
    final int N = 10;
    final Program P = new Program(new Build().immediate(Ex))
     {protected void code()
       {final Int  a = new Int("a").set(N);
        new ForCount(N)
         {void body(Int Index)
           {final Bit b = new Bit().clear();
            new If (b)
             {void Then() {}
              void Else()
               {new If (b)
                 {void Then() {}
                  void Else() {final Int i = new Int("a").set(10); i.inc(); i.ok(11); a.inc(); a.ok(Index.Add(11));}
                 };
               }
             };
           }
         };
        dumpProgramState("AAAA");
        execute();
       }
     };
   }

  static void test_ifInc()
   {          test_ifInc(true);
              test_ifInc(false);
   }

  static void test_forLoops(Boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex))
     {protected void code()
       {final Int  a = new Int("a").set(0);
        new For(One, new Int(10))
         {void body(Int Index, Bit Continue)
           {new If (Index.le(2))
             {void Then() {a.add(01);}
              void Else() {a.add(11);}
             };
            Continue.set(Index.lt(3));
           }
         };
        a.ok(13);
        dumpProgramState("AAAA");
        a.set(0);
        new ForCount(1, 4)
         {void body(Int Index)
           {new If (Index.le(2))
             {void Then() {a.add(02);}
              void Else() {a.add(22);}
             };
           }
         };
        a.ok(26);
        dumpProgramState("BBBB");
        execute();
       }
     };
   }

  static void test_forLoops()
   {          test_forLoops(true);
              test_forLoops(false);
   }

  static void test_fastInt (Boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex))
     {protected void code()
       {final Int a = new FastInt("a");
        final Int b = new FastInt("b");
        final Int c = new     Int("c");
        a.inc();
        a.inc();
        a.ok(2);
        c.set(a);
        b.set(c);
        b.ok(2);
        a.eq(c).ok(true);
        a.ne(c).ok(false);
        a.lt(c).ok(false);
        a.le(c).ok(true);
        a.ge(c).ok(true);
        a.gt(c).ok(false);
        a.add(c);
        a.ok(4);
        c.add(a);
        c.ok(6);
        new ForCount(new Int(2))
         {void body(Int Index)
           {c.inc();
           }
          boolean fast() {return true;}
         };
        c.ok(8);
        execute();
       }
     };
   }

  static void test_fastInt()
   {          test_fastInt(true);
              test_fastInt(false);
   }

  static void test_pcConstant (Boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex))
     {protected void code()
       {final Int a = new Int("a").set(1);
        a.add(2);
        a.ok(3);
        execute();
       }
     };
   }

  static void test_pcConstant()
   {          test_pcConstant(true);
              test_pcConstant(false);
   }

  static void test_compareZero (Boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex))
     {protected void code()
       {final Int a = new FastInt("a");
        final Int b = new     Int("b").set(0);
        a.ez().ok(true);
        a.nz().ok(false);
        b.ez().ok(true);
        b.nz().ok(false);
        a.inc();
        b.inc();
        a.ok(1);
        a.ez().ok(!true);
        a.nz().ok(!false);
        b.ok(1);
        b.ez().ok(!true);
        b.nz().ok(!false);
        execute();
       }
     };
   }

  static void test_compareZero()
   {          test_compareZero(true);
              test_compareZero(false);
   }

  static void test_upDown (Boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex))
     {protected void code()
       {final Int a = new Int("a").set(1);
        final Int b = new Int("b", 2);
        a.Up  () .ok(2);
        a.Up  (2).ok(4);
        a.Up  (b).ok(4);
        a.up  (3).ok(8);
        a.Down() .ok(4);
        a.Down(2).ok(2);
        a.Down(b).ok(2);
        a.down(3).ok(1);
        execute();
       }
     };
   }

  static void test_upDown()
   {          test_upDown(true);
              test_upDown(false);
   }

  static void test_maxMin (Boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex))
     {protected void code()
       {final Int a = new Int("a", 2);
        final Int b = new Int("b", 4);
        a.Max(4).ok(4);
        a.Min(4).ok(a);
        a.Max(b).ok(b);
        a.Min(b).ok(a);
        execute();
       }
     };
   }

  static void test_maxMin()
   {          test_maxMin(true);
              test_maxMin(false);
   }

  static void test_lock (boolean Ex)
   {sayCurrentTestName();

    new Program(new Build().name("main").memory(8, addressToOne()))
     {protected void code()
       {final Memory m = mainMemory;
        final Int    a = new Int("a").set(0);
        final Int    l = new Int("l", 2);
        final Int    L = new Int("L", 3);

        m.putInt(new Int(2), One);
        m.putInt(new Int(3), One);
        ok(()->m.printLocks(), """
Locks, size: 2
    #   Area  Trans
    1      2      0
    2      3      0
""");
        m.getLockInstruction(l);
        m.freeLockInstruction(l);
        m.getLockInstruction(L);
        m.getLockInstruction(l);
        //stop(m.printLocks());
        ok(()->m.printLocks(), """
Locks, size: 2
    #   Area  Trans
    1      2      0
    2      3      0
""");
        a.inc();
        m.freeLockInstruction(l);
        m.freeLockInstruction(L);
        a.ok(1);
        //stop(m.printLocks());
        ok(()->m.printLocks(), "No locks held\n");
       }
     };
   }

  static void test_lock()
   {          test_lock(true);
              test_lock(false);
   }

  static void test_lockedMemory ()
   {sayCurrentTestName();

    new Program(new Build().name("main").memory(8).immediate(true))
     {protected void code()
       {final Memory m = mainMemory;
        final Int a = new Int("a", 1);

        stopTest(()->m.putInt(a, a), "Cannot access unlocked memory area: 1");
        getLock(a);
        m.putInt(a, a);
        freeLock(a);

        getLock(a);
        transactionId(1);
        stopTest(()->m.putInt(a, a), "Unable to access memory locked by a different transaction. Memory area: 1 was locked by transaction: 0 but this is transaction: 1");
        stopTest(()->freeLock(a),    "Unable to free memory lock obtained by a different transaction. Memory area: 1 was locked by transaction: 0 but this is transaction: 1");
        executing(null);                                                                                                // Clean up after previous stop - this is an unfortunate side effect which is not worth fixing because stopping should not occur in the production chip
        stopTest(()->m.getInt(a),    "Unable to access memory locked by a different transaction. Memory area: 1 was locked by transaction: 0 but this is transaction: 1");
        stopTest(()->freeLock(a),    "Unable to free memory lock obtained by a different transaction. Memory area: 1 was locked by transaction: 0 but this is transaction: 1");
        executing(null);                                                                                                // Clean up after previous stop - this is an unfortunate side effect which is not worth fixing because stopping should not occur in the production chip
        transactionId(0);
        freeLock(a);

        getLock(a);
        final Int c = m.getInt(a);
        c.ok(1);
        ok(printLocks(), """
    #   Area  Trans
    1      1      0
""");
        freeLock(a);
        ok(printLocks(), "");
       }
     };
   }

  static void test_push (boolean Ex)
   {sayCurrentTestName();
    final int            N = 10;
    final Stack<Integer> S = new Stack<>();
    new Program(new Build().immediate(Ex))
     {protected void code()
       {new ForCount(N)
         {void body(Int Index)
           {push(S, ()->Index.i());
           }
         };
        execute();
       }
     };
    ok(S, "[0, 1, 2, 3, 4, 5, 6, 7, 8, 9]");
   }

  static void test_push()
   {          test_push(true);
              test_push(false);
   }

  static void test_Until (boolean Ex)
   {sayCurrentTestName();
    final int            N = 10;
    final Stack<Integer> S = new Stack<>();
    new Program(new Build().immediate(Ex))
     {protected void code()
       {new Until()
         {void body(Int Index, Bit Continue)
           {push(S, ()->Index.i());
            Continue.set(Index.lt(10));
           }
         };
        execute();
       }
     };
    ok(S, "[0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10]");
   }

  static void test_Until()
   {          test_Until(true);
              test_Until(false);
   }

  static void test_remoteExecution ()
   {sayCurrentTestName();
    new Program(new Build().cs(2).immediate(false))
     {protected void code()
       {final Int a = new Int("a");
        final Int b = new Int("b");
        final Int c = new Int("c");
        final Int k = new Int("k", 64);
        final RemoteExecution s = new RemoteExecution(new Int(0), computables( ), b)
         {void remoteExecutionBody()
           {b.set(k);
             b.up();
           }
         };
        final RemoteExecution t = new RemoteExecution(new Int(1), computables(b), c)
         {void remoteExecutionBody()
           {c.set(b.Up());
           }
         };

        b.ok(128);
        c.ok(256);
        freeAllLocks();
        execute();
       }
     };
   }

  static void test_remoteExecutionVars ()
   {sayCurrentTestName();
    new Program(new Build().cs(3).immediate(false).memory(8, addressToOne()))
     {protected void code()
       {final Memory m = mainMemory;
        final Int  a = new  Int("a");
        final Int  b = new  Int("b");
        final Bint c = new Bint("c");

        new RemoteExecution(new Int(1), computables(), a, b, c)
         {void remoteExecutionBody()
           {a.set(3); b.set(a); c.set(a);
           }
         };
        a.ok(3);
        b.ok(3);
        c.ok(3);
        final Int d = new Int("d").set(a).add(b);
        a.valid().ok(true);
        b.valid().ok(true);
        c.valid().ok(true);
        freeArea(new Int(1));
        a.valid().ok(false);
        b.valid().ok(false);
        c.valid().ok(false);

        new RemoteExecution(new Int(2), computables(), b)
         {void remoteExecutionBody()
           {b.set(6);
           }
         };
        b.ok(6);
        freeAllLocks();
        execute();
        ok(a.areas,   2);
        ok(b.areas,   6);
        ok(c.b.areas, 2);
        ok(c.i.areas, 2);
       }
     };
   }

  static void test_currentTestNumber (int T)
   {sayCurrentTestName();
    final String server = "server";
    if (mainArg(server) != null)                                                                                        // On the server
     {if (runTestCurrent != T) stop("Wrong test number:", T, "expected:", runTestCurrent);
     }
    else startCopies(1, server, "runTest="+T);                                                                          // Start server as a copy of this program with additional parameters
   }

  static void test_switch (boolean Ex)
   {sayCurrentTestName();
    new Program(new Build().immediate(Ex))
     {protected void code()
       {final Int a = new  Int("a");
        final Int b = new  Int("b");
        final Int c = new  Int("c");

        a.set(2);
        new Switch(8, a)
         {void switchCase(int i)
           {b.set(2*i);
            c.set(3*i);
           }
         };
        b.ok(4);
        c.ok(6);
        execute();
       }
     };
   }

  static void test_switch()
   {          test_switch(true);
              test_switch(false);
   }

  static void test_ui(boolean Ex)
   {sayCurrentTestName();
    final Program P = new Program(new Build().immediate(Ex).memory(20))
     {protected void code()
       {final Memory     m = mainMemory;
        final Memory.Ref a = m.new Ref(false).setBase(Zero);
        final Memory.Ref b = m.new Ref(false).setBase(new Int(10));
        final UiVar      c = new UiVar( "c", 4, 3, 2, 1);
        final UiVar      d = new UiVar( "d", 1, 1, 1, 1);
        final UiRef     ra = new UiRef("ra", a, 4);
        final UiRef     rb = new UiRef("rb", b, 4);
        ra.assign(c);
        rb.assign(ra);
        d .assign(rb);
        d.printUi().ok("""
Unsigned Integer: size:  4, valid: 1
    #  Value
    0      4
    1      3
    2      2
    3      1
""");
        new I()
         {void a()
           {ok(printMainMemory(), """
Main Memory: 20
   0     4    3    2    1    0    0    0    0    0    0  |
  10     4    3    2    1    0    0    0    0    0    0  |
""");
           }
          boolean trace() {return false;}
         };
        execute();
       }
     };
   }

  static void test_ui()
   {test_ui(true);
    test_ui(false);
   }

  static void oldTests()                                                                                                // Tests thought to be in good shape
   {if (runTest( 1)) test_ifThen();
    if (runTest( 2)) test_ifElse();
    if (runTest( 3)) test_forCount();
    if (runTest( 4)) test_For();
    if (runTest( 5)) test_addition();
    if (runTest( 6)) test_programming();
    if (runTest( 7)) test_clearSet();
    if (runTest( 8)) test_andOr();
    if (runTest( 9)) test_add();
    if (runTest(10)) test_fibonacci();
    if (runTest(11)) test_mod();
    if (runTest(12)) test_incremental();
    if (runTest(13)) test_remote();
    if (runTest(14)) test_variables();
    if (runTest(15)) test_mem();
    if (runTest(16)) test_namedMemory();
    if (runTest(17)) test_memory();
//  if (runTest(18)) test_memoryNegative();                                                                             // No longer using negative numbers per OpenROAD
    if (runTest(19)) test_memoryRef();
    if (runTest(20)) test_verilogArray();
    if (runTest(21)) test_arrayConstant();
    if (runTest(22)) test_lastInstructionBase();
    if (runTest(23)) test_boolean();
    if (runTest(24)) test_ifInc();
    if (runTest(25)) test_forLoops();
    if (runTest(26)) test_fastInt();
    if (runTest(27)) test_pcConstant();
    if (runTest(28)) test_compareZero();
    if (runTest(29)) test_upDown();
    if (runTest(30)) test_maxMin();
    if (runTest(31)) test_lock();
    if (runTest(32)) test_push();
    if (runTest(33)) test_Until();
    if (runTest(34)) test_remoteExecution();
    if (runTest(35)) test_currentTestNumber(35);
    if (runTest(36)) test_remoteExecutionVars();
    if (runTest(37)) test_switch();
    if (runTest(38)) test_memoryCopy();
    if (runTest(39)) test_ui();
    if (runTest(40)) {}
   }

  static void newTests()                                                                                                // Tests being worked on
   {oldTests();
    //test_ui();
   }

  public static void main(String[] args)                                                                                // Test if called as a program
   {mainArguments = args;                                                                                               // Test groups if supplied
    try                                                                                                                 // Get a traceback in a format clickable in Geany if something goes wrong to speed up debugging.
     {deleteAllFilesInVerilogTestsFolder();                                                                             // Delete generated Verilog files created by a prior run of the current test
      if (github_action) oldTests(); else newTests();                                                                   // Tests to run
      if (coverageAnalysis && github_action) coverageAnalysis(12);                                                      // Code coverage
      printExecutionCoverageGlobal(10);                                                                                 // Find locations in the java code that generated instructions that were never tested
      testSummary();                                                                                                    // Summarize test results
      executionStatistics();                                                                                            // Program execution statistics
      System.exit(testsFailed);
     }
    catch(Exception e)                                                                                                  // Get a traceback in a format clickable in Geany
     {System.err.println(e);
      System.err.println(fullTraceBack(e));
      System.exit(1);
     }
   }
 }
// https://github.com/philiprbrenan/btreeList/compare/4959401c15b32b6ebce02c42e1f6ac91794a2fbc...0c52bfb8ed3ea8b28b10ccb501f836654aea5f16
// https://github.com/philiprbrenan/btreeList/compare/oldSha...newSha                                                    // Compare github commits
// https://github.com/OWNER/REPOSITORY/compare/OLD_SHA...NEW_SHA.patch
// ^(.{10,119}|.{121,})//                                                                                               // Misplaced comment markers
// \b[A-Za-z_$][A-Za-z0-9_$]*(?:| {2,})\(.*?\)(?: *//[^\r\n]*)?(?:\r?\n *//[^\r\n]*)* *\{                               // Methods declared without intervening space
