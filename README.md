# linkja-salt-engine

## Building
linkja-salt-engine needs Java 25 (e.g. [Eclipse Temurin](https://adoptium.net/)) and [Maven](https://maven.apache.org/).

The tests call the linkja C library. The `lib` folder holds a Windows build and an Intel-only macOS build. On any other machine, compile the library from the `develop` branch of [linkja-crypto](https://github.com/MRAIA-ORG/linkja-crypto). The public build is enough, because linkja-salt-engine uses only functions that it holds (salt generation and the library signature). It needs OpenSSL 3 and CMake (e.g. `brew install openssl@3 cmake`). From a linkja-crypto clone beside this one, with `JAVA_HOME` set to Java 25:

```
cmake . -DINCLUDE_SECRETS=OFF -DCMAKE_BUILD_TYPE=Release
make linkjacrypto
```

On macOS, add `-DOPENSSL_ROOT_DIR="$(brew --prefix openssl@3)"` to the `cmake` command.

Then, from this folder:

`mvn clean package -Dnative.lib.dir=../linkja-crypto/target`

This compiles the code, runs all unit tests, and puts the JARs in the `target` folder, e.g. `target/SaltEngine-0.5-jar-with-dependencies.jar`, which holds all dependency JARs. If you do not give `native.lib.dir`, the tests look for the library in the `lib` folder.

CI runs the same steps on each pull request. See `.github/workflows/ci.yml`.

## Program Use
You can run the executable JAR file using the standard Java command:
`java -jar SaltEngine-0.5-jar-with-dependencies.jar`

The program has two modes that can be invoked - the primary one (enabled with `--generateProject`) will create a set of salt files for multiple sites in a project.
The second mode allows you to add one or more sites to an existing project (enabled with `--addSites`).

For hashing, linkja-salt-engine uses a special C library (.dll/.dylib/.so, depending on your operating system).  You will need to tell Java where to find this library when you try to run the program.  Otherwise, you will get an error:

```
Exception in thread "main" java.lang.UnsatisfiedLinkError: no linkjacrypto in java.library.path:
```

A redistributable version of the library is provided in this repository under the `lib` folder.  The library may be placed in any directory found by the Java library path.  If you would like to specify the library, you can include the `-Djava.library.path=` option when running the program.
This can be the same directory as the linkja-salt-engine JAR file (e.g., `-Djava.library.path=.`).

If you specify `--version`, the program will display the application version.  

Note that where files are used for input, they can be specified as a relative or absolute path. Save the site file as UTF-8. A byte order mark at the start, e.g. from the Excel file type "CSV UTF-8", is ignored.


### Generate Project
Usage: `java -jar SaltEngine-0.5-jar-with-dependencies.jar --generateProject`

The program is expecting a minimum of two parameters:

```
 -sf,--siteFile <arg>              The path to a file containing the site definitions
 -pn,--projectName <arg>           The name of the project to create
```

### Add Sites to Existing Project
Usage: `java -jar SaltEngine-0.5-jar-with-dependencies.jar --addSites`

The program is expecting a minimum of two parameters:

```
 -sf,--siteFile <arg>              The path to a file containing the site definitions
 -salt,--saltFile <arg>            The path to your salt file for the existing project
```

### Examples

Display the version information

```
java -Djava.library.path=. -jar SaltEngine-0.5-jar-with-dependencies.jar --version
```

Create salt files for a project named 'Test Project', for all sites specified in a
file named `sites.csv`.  The CSV file is located in a subdirectory (`data`) relative to 
where the JAR is located.

```
java -Djava.library.path=. -jar SaltEngine-0.5-jar-with-dependencies.jar --generateProject --siteFile data/sites.csv --projectName "Test Project"
```

### Characters That Are Refused
A salt file puts its five values on one line with commas between them: site ID, site name, private salt, project salt, project name. A comma in a name moves the values after it one place, and that site then makes hashes that match nobody.

Both modes stop before they write a salt file when a site ID, a site name or the project name has one of these characters:

* a comma (`,`)
* a carriage return
* a line feed

A site ID and the project name are also part of file names in the other Linkja programs. So both modes also stop
when one of these two values has:

* a slash (`/`) or a backslash (`\`)
* two dots together (`..`)
* a vertical bar (`|`) or a double quote (`"`)
* a control character (e.g. a tab)

For a comma, a carriage return or a line feed, the message gives the value and the character. For the characters in
the second list, the message gives the name of the field and the refused characters. It does not give the value.

The message shows a carriage return as `\r` and a line feed as `\n`. Change the value and run the program again.

`--addSites` also stops when the existing salt file does not have exactly one line with five values. Make that salt file again, as the next section says.

Both modes also stop before they write a file when a target salt file is already in the folder (e.g. a second run on the same day). They also stop when two sites give the same salt file name. Names are compared without case.

To run again, use a new folder, or move the named files out of the folder. Each `--generateProject` run makes a new project salt, so send the new files to all sites. Do not mix them with files of an earlier run.

### Make One Salt File Again
Do not use `--generateProject` for one site, because it makes a new project salt. Use `--addSites`. It takes the project salt and the project name from the salt file that you give it.

1. Make a new folder. In it, make a site list that holds only the site of the bad salt file. Remove the characters above from its site ID and site name.
2. Run `--addSites` with that site list and the good salt file of another site of the same project, e.g.

```
java -Djava.library.path=. -jar SaltEngine-0.5-jar-with-dependencies.jar --addSites --siteFile repair/sites.csv --saltFile Project_001_20261225.txt
```

3. Send the new file from that folder to the site. It has the project salt of the project and a new private salt. Do not use the bad file again.

If no salt file of the project is good (e.g. the project name had a comma), `--addSites` cannot read the project salt. Run `--generateProject` for all sites, with a project name without the characters above, and send the new files to all sites.

### Find a Salt File With More Than Five Values
A good salt file has one line with exactly four commas. To check all salt files in a folder (macOS or Linux), run this in that folder:

```
awk -F',' 'NF != 5 { print FILENAME ": " NF " values" }' *.txt
```

The command prints nothing when each line has five values. It prints the file name and the number of values for each line that does not, e.g. `Project_002_20261225.txt: 6 values`. It does not print the values.

The command only counts the values on each line, so it does not find each file that `--addSites` refuses. For example, it prints nothing for these files:

* a file with two or more good lines
* an empty file
* a file with a carriage return in a name

### Salt File Permissions
On Linux and macOS, new salt files are created with owner-only permissions (`0600`, `rw-------`). If another user account on the same machine needs to read a new salt file, grant access on purpose.

Salt files created by earlier versions keep their existing permissions. On Linux and macOS, restrict older salt files with `chmod 600 <salt-file>`.

Note that folder access control lists (ACLs) that inherit read rules onto new files can still grant read access on macOS or Linux even when the file mode is `0600`. Store salt files in a private folder without inherited read ACLs.
