package com.lms.service;

import com.lms.dto.UserResponse;
import com.lms.entity.ApprovalStatus;
import com.lms.entity.Role;
import com.lms.entity.User;
import com.lms.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.io.File;
import java.sql.Connection;
import java.time.Instant;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class AdminControlCenterService {

    private final UserRepository userRepository;
    private final UserService userService;
    private final CourseRepository courseRepository;
    private final StudyMaterialRepository studyMaterialRepository;
    private final QuizRepository quizRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final AssignmentRepository assignmentRepository;
    private final AssignmentSubmissionRepository assignmentSubmissionRepository;
    private final AttendanceSessionRepository attendanceSessionRepository;
    private final AttendanceRecordRepository attendanceRecordRepository;
    private final GradeRepository gradeRepository;
    private final DiscussionThreadRepository discussionThreadRepository;
    private final AcademicCalendarRepository calendarEventRepository;
    private final AnnouncementRepository announcementRepository;
    private final FacultyDocumentRepository facultyDocumentRepository;
    private final DataSource dataSource;

    public AdminControlCenterService(UserRepository userRepository,
                                     UserService userService,
                                     CourseRepository courseRepository,
                                     StudyMaterialRepository studyMaterialRepository,
                                     QuizRepository quizRepository,
                                     QuizAttemptRepository quizAttemptRepository,
                                     AssignmentRepository assignmentRepository,
                                     AssignmentSubmissionRepository assignmentSubmissionRepository,
                                     AttendanceSessionRepository attendanceSessionRepository,
                                     AttendanceRecordRepository attendanceRecordRepository,
                                     GradeRepository gradeRepository,
                                     DiscussionThreadRepository discussionThreadRepository,
                                     AcademicCalendarRepository calendarEventRepository,
                                     AnnouncementRepository announcementRepository,
                                     FacultyDocumentRepository facultyDocumentRepository,
                                     DataSource dataSource) {
        this.userRepository = userRepository;
        this.userService = userService;
        this.courseRepository = courseRepository;
        this.studyMaterialRepository = studyMaterialRepository;
        this.quizRepository = quizRepository;
        this.quizAttemptRepository = quizAttemptRepository;
        this.assignmentRepository = assignmentRepository;
        this.assignmentSubmissionRepository = assignmentSubmissionRepository;
        this.attendanceSessionRepository = attendanceSessionRepository;
        this.attendanceRecordRepository = attendanceRecordRepository;
        this.gradeRepository = gradeRepository;
        this.discussionThreadRepository = discussionThreadRepository;
        this.calendarEventRepository = calendarEventRepository;
        this.announcementRepository = announcementRepository;
        this.facultyDocumentRepository = facultyDocumentRepository;
        this.dataSource = dataSource;
    }

    public Map<String, Object> getRegistrationsOverview() {
        List<UserResponse> pendingStudents = userService.getPendingStudents();
        List<UserResponse> pendingTeachers = userService.getPendingTeachers();
        List<UserResponse> approvedStudents = userService.getApprovedStudents();
        List<UserResponse> approvedTeachers = userService.getApprovedTeachers();
        List<UserResponse> rejected = userService.getRejectedUsers();

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("pendingStudents", pendingStudents);
        result.put("pendingTeachers", pendingTeachers);
        result.put("approvedStudents", approvedStudents);
        result.put("approvedTeachers", approvedTeachers);
        result.put("rejectedRegistrations", rejected);
        return result;
    }

    public Map<String, Object> getAcademicOverview() {
        Map<String, Object> overview = new LinkedHashMap<>();
        overview.put("totalCourses", courseRepository.count());
        overview.put("totalMaterials", studyMaterialRepository.count());
        overview.put("totalQuizzes", quizRepository.count());
        overview.put("totalQuizAttempts", quizAttemptRepository.count());
        overview.put("totalAssignments", assignmentRepository.count());
        overview.put("totalSubmissions", assignmentSubmissionRepository.count());
        overview.put("totalAttendanceSessions", attendanceSessionRepository.count());
        overview.put("totalAttendanceRecords", attendanceRecordRepository.count());
        overview.put("totalGrades", gradeRepository.count());
        overview.put("totalDiscussions", discussionThreadRepository.count());
        overview.put("totalCalendarEvents", calendarEventRepository.count());
        overview.put("totalAnnouncements", announcementRepository.count());
        overview.put("totalFacultyDocuments", facultyDocumentRepository.count());

        // Top recent academic items for unified Control Center supervision (null-safe map entries)
        overview.put("recentMaterials", studyMaterialRepository.findTop10ByOrderByCreatedAtDesc().stream()
                .map(m -> nullableMap(
                        "id", m.getId(),
                        "title", m.getTitle(),
                        "courseTitle", m.getCourse() != null ? m.getCourse().getTitle() : null,
                        "fileType", m.getFileType(),
                        "published", m.isPublished(),
                        "uploadedBy", m.getUploadedBy() != null ? m.getUploadedBy().getName() : "Faculty",
                        "createdAt", m.getCreatedAt()
                )).toList());

        overview.put("recentQuizzes", quizRepository.findTop10ByOrderByCreatedAtDesc().stream()
                .map(q -> nullableMap(
                        "id", q.getId(),
                        "title", q.getTitle(),
                        "courseTitle", q.getCourse() != null ? q.getCourse().getTitle() : null,
                        "totalMarks", q.getTotalMarks(),
                        "active", q.isActive(),
                        "createdAt", q.getCreatedAt()
                )).toList());

        overview.put("recentAssignments", assignmentRepository.findTop10ByOrderByCreatedAtDesc().stream()
                .map(a -> nullableMap(
                        "id", a.getId(),
                        "title", a.getTitle(),
                        "courseTitle", a.getCourse() != null ? a.getCourse().getTitle() : null,
                        "maxMarks", a.getMaxMarks(),
                        "deadline", a.getDeadline()
                )).toList());

        overview.put("recentAttendanceSessions", attendanceSessionRepository.findTop10ByOrderByCreatedAtDesc().stream()
                .map(s -> nullableMap(
                        "id", s.getId(),
                        "courseTitle", s.getCourse() != null ? s.getCourse().getTitle() : null,
                        "teacherName", s.getTeacher() != null ? s.getTeacher().getName() : null,
                        "sessionDate", s.getSessionDate(),
                        "topic", s.getTopic()
                )).toList());

        overview.put("recentGrades", gradeRepository.findTop10ByOrderByCreatedAtDesc().stream()
                .map(g -> nullableMap(
                        "id", g.getId(),
                        "studentName", g.getStudent() != null ? g.getStudent().getName() : null,
                        "studentMobile", g.getStudent() != null ? g.getStudent().getMobileNumber() : null,
                        "courseTitle", g.getCourse() != null ? g.getCourse().getTitle() : null,
                        "marks", g.getMarks(),
                        "totalMarks", g.getTotalMarks()
                )).toList());

        overview.put("recentDiscussions", discussionThreadRepository.findTop10ByOrderByCreatedAtDesc().stream()
                .map(t -> nullableMap(
                        "id", t.getId(),
                        "title", t.getTitle(),
                        "courseId", t.getCourse() != null ? t.getCourse().getId() : null,
                        "courseTitle", t.getCourse() != null ? t.getCourse().getTitle() : null,
                        "authorName", t.getAuthor() != null ? t.getAuthor().getName() : null,
                        "pinned", t.isPinned(),
                        "createdAt", t.getCreatedAt()
                )).toList());

        return overview;
    }

    private Map<String, Object> nullableMap(Object... keyValues) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < keyValues.length; i += 2) {
            map.put(String.valueOf(keyValues[i]), keyValues[i + 1]);
        }
        return map;
    }

    public Map<String, Object> getBackupStatus() {
        List<Map<String, Object>> backupFiles = new ArrayList<>();
        String[] dirs = {"backups", "../backups", "backend/database", "database"};
        for (String dirPath : dirs) {
            File dir = new File(dirPath);
            if (dir.exists() && dir.isDirectory()) {
                File[] files = dir.listFiles((d, name) -> name.endsWith(".sql") && (name.contains("backup") || name.contains("pre_reset")));
                if (files != null) {
                    Arrays.sort(files, Comparator.comparingLong(File::lastModified).reversed());
                    for (File f : files) {
                        backupFiles.add(Map.of(
                                "name", f.getName(),
                                "directory", dir.getName(),
                                "sizeBytes", f.length(),
                                "lastModified", Instant.ofEpochMilli(f.lastModified()).toString()
                        ));
                    }
                }
            }
        }
        Map<String, Object> status = new LinkedHashMap<>();
        status.put("status", backupFiles.isEmpty() ? "NO_EXTERNAL_BACKUP_FOUND" : "VERIFIED");
        status.put("backupCount", backupFiles.size());
        status.put("backups", backupFiles);
        status.put("checkedAt", Instant.now().toString());
        return status;
    }

    public Map<String, Object> getSystemHealth() {
        Map<String, Object> health = new LinkedHashMap<>();
        boolean dbConnected = false;
        String dbProduct = "Unknown";
        try (Connection conn = dataSource.getConnection()) {
            dbConnected = conn.isValid(3);
            dbProduct = conn.getMetaData().getDatabaseProductName() + " " + conn.getMetaData().getDatabaseProductVersion();
        } catch (Exception ignored) {
            dbConnected = false;
        }
        health.put("application", "Galgotias LMS 3.0");
        health.put("status", dbConnected ? "UP" : "DEGRADED");
        health.put("databaseConnected", dbConnected);
        health.put("databaseEngine", dbProduct);
        health.put("javaVersion", System.getProperty("java.version"));
        health.put("superAdminCount", userRepository.countByRole(Role.SUPER_ADMIN));
        health.put("activeStudents", userRepository.countByRoleAndActiveTrue(Role.STUDENT));
        health.put("activeTeachers", userRepository.countByRoleAndActiveTrue(Role.TEACHER));
        health.put("pendingApprovals", userRepository.countByRoleAndApprovalStatus(Role.STUDENT, ApprovalStatus.PENDING)
                + userRepository.countByRoleAndApprovalStatus(Role.TEACHER, ApprovalStatus.PENDING));
        health.put("timestamp", Instant.now().toString());
        return health;
    }
}
