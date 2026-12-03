using System;
using System.Threading;

internal static class Adb
{
    private static int Main(string[] args)
    {
        if (args.Length >= 2 && args[0] == "devices" && args[1] == "-l")
        {
            Console.WriteLine("List of devices attached");
            Console.WriteLine("benchmark-device device model:Fixture");
            return 0;
        }
        if (args.Length < 3 || args[0] != "-s" || args[1] != "benchmark-device" || args[2] != "logcat")
            return 1;

        for (int start = 0; start < 1200; start += 30)
        {
            for (int line = start; line < start + 30; line++)
                Console.WriteLine("I/Fixture: line_" + line.ToString("D4"));
            Thread.Sleep(25);
        }
        return 0;
    }
}
