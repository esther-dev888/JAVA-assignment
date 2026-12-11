# Self Defence Academy Management System (SDAMS)

**Module:** CT038-3-2-OODJ – Object Oriented Development with Java  
**Institution:** Asia Pacific University of Technology and Innovation (APU)  
**Technology Stack:** Pure Java (JDK 21+), Java Swing GUI, Pipe-Delimited Text File Storage (`demo-data/*.txt`)

---

## How to Compile and Run

### Windows (CMD)
From the `JAVA-assignment` root folder (where `demo-data` and `source code` are located):

```bat
mkdir out
cd "source code"
javac -d ..\out *.java
cd ..
java -cp out SDAMSApp
```

### macOS / Linux (Terminal)
From the `JAVA-assignment` root folder:

```bash
mkdir -p out
javac -d out "source code"/*.java
java -cp out SDAMSApp
```

*(Optional)* You can also pass a custom data directory path:

```bash
java -cp out SDAMSApp /path/to/demo-data
```

---

## Demo Accounts (`demo-data/users.txt`)

All demo accounts below use the password **`pass123`**:

| Role | Username | Password | User ID | Name |
|---|---|---|---|---|
| Manager | `manager1` | `pass123` | `MGR001` | Daniel Lim |
| Administrator | `admin1` | `pass123` | `ADM001` | Aisha Rahman |
| Instructor | `instructor1` | `pass123` | `INS001` | Kenji Tan |
| Instructor | `instructor2` | `pass123` | `INS002` | Priya Nair |
| Facilities Officer | `facility1` | `pass123` | `FAC001` | Hafiz Ismail |
| Attendance Officer | `attendance1` | `pass123` | `ATT001` | Mei Ling Wong |
| Student | `student1` | `pass123` | `STU001` | Adam Hakim |
| Student | `student2` | `pass123` | `STU002` | Chloe Chong |
| Student | `student3` | `pass123` | `STU003` | Rohan Kumar |

---

## Project Structure

- `source code/SDAMSApp.java` — Unified entry point, Login screen, session bar, Logout, and role-based routing for all 6 roles.
- `source code/AuthService.java` — PBKDF2-HMAC-SHA256 authentication against `demo-data/users.txt`.
- `source code/ManagerPanel.java`, `AdminPanel.java`, `UserService.java`, `UserStore.java` — Manager & Administrator modules.
- `source code/InstructorPanel.java`, `InstructorService.java` — Instructor module.
- `source code/FacilitiesPanel.java`, `FacilitiesService.java` — Facilities Officer module.
- `source code/InsFacDomain.java`, `InsFacService.java`, `InsFacWorkspace.java` — Shared OOP domain, persistence, and Swing workspace base for Instructor & Facilities Officer.
- `source code/StudentPanel.java`, `StudentService.java`, `StudentStore.java` — Student module.
- `source code/AttendancePanel.java`, `AttendanceService.java`, `AttendanceStore.java` — Attendance Officer module.
- `demo-data/*.txt` — Pipe-delimited (`|`) text files storing all system records.