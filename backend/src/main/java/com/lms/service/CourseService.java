package com.lms.service;

import com.lms.dto.CourseRequest;
import com.lms.dto.CourseResponse;
import com.lms.entity.AcademicCalendarEvent;
import com.lms.entity.Announcement;
import com.lms.entity.Assignment;
import com.lms.entity.AssignmentSubmission;
import com.lms.entity.AttendanceSession;
import com.lms.entity.Course;
import com.lms.entity.Lesson;
import com.lms.entity.Module;
import com.lms.entity.Quiz;
import com.lms.entity.QuizQuestion;
import com.lms.entity.Role;
import com.lms.entity.StudyMaterial;
import com.lms.entity.User;
import com.lms.exception.ForbiddenException;
import com.lms.exception.ResourceNotFoundException;
import com.lms.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class CourseService {

    private final CourseRepository courseRepository;
    private final UserRepository userRepository;
    private final ModuleRepository moduleRepository;
    private final LessonRepository lessonRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final QuizRepository quizRepository;
    private final QuizQuestionRepository quizQuestionRepository;
    private final QuizOptionRepository quizOptionRepository;
    private final QuizAttemptRepository quizAttemptRepository;
    private final AssignmentRepository assignmentRepository;
    private final AssignmentSubmissionRepository assignmentSubmissionRepository;
    private final GradeRepository gradeRepository;
    private final LessonProgressRepository lessonProgressRepository;
    private final NotificationService notificationService;
    private final AuditLogService auditLogService;

    @Autowired(required = false)
    private StudyMaterialRepository studyMaterialRepository;

    @Autowired(required = false)
    private StudyMaterialBookmarkRepository studyMaterialBookmarkRepository;

    @Autowired(required = false)
    private AttendanceSessionRepository attendanceSessionRepository;

    @Autowired(required = false)
    private DiscussionThreadRepository discussionThreadRepository;

    @Autowired(required = false)
    private AnnouncementRepository announcementRepository;

    @Autowired(required = false)
    private AcademicCalendarRepository academicCalendarRepository;

    @Autowired(required = false)
    private CertificateRepository certificateRepository;

    @Autowired(required = false)
    private FileStorageService fileStorageService;

    @Autowired
    public CourseService(CourseRepository courseRepository,
                         UserRepository userRepository,
                         ModuleRepository moduleRepository,
                         LessonRepository lessonRepository,
                         EnrollmentRepository enrollmentRepository,
                         QuizRepository quizRepository,
                         QuizQuestionRepository quizQuestionRepository,
                         QuizOptionRepository quizOptionRepository,
                         QuizAttemptRepository quizAttemptRepository,
                         AssignmentRepository assignmentRepository,
                         AssignmentSubmissionRepository assignmentSubmissionRepository,
                         GradeRepository gradeRepository,
                         LessonProgressRepository lessonProgressRepository,
                         NotificationService notificationService,
                         AuditLogService auditLogService) {
        this.courseRepository = courseRepository;
        this.userRepository = userRepository;
        this.moduleRepository = moduleRepository;
        this.lessonRepository = lessonRepository;
        this.enrollmentRepository = enrollmentRepository;
        this.quizRepository = quizRepository;
        this.quizQuestionRepository = quizQuestionRepository;
        this.quizOptionRepository = quizOptionRepository;
        this.quizAttemptRepository = quizAttemptRepository;
        this.assignmentRepository = assignmentRepository;
        this.assignmentSubmissionRepository = assignmentSubmissionRepository;
        this.gradeRepository = gradeRepository;
        this.lessonProgressRepository = lessonProgressRepository;
        this.notificationService = notificationService;
        this.auditLogService = auditLogService;
    }

    public List<CourseResponse> getAllActiveCourses() {
        return courseRepository.findByActiveTrue().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public List<CourseResponse> getAllCourses() {
        return courseRepository.findAll().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public CourseResponse getCourseById(Long id) {
        return getCourseById(id, null);
    }

    public CourseResponse getCourseById(Long id, String requesterEmail) {
        Course course = courseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + id));
        if (!course.isActive()) {
            if (requesterEmail == null) {
                throw new ForbiddenException("This course is not publicly available");
            }
            User user = userRepository.findByLoginIdentifier(requesterEmail)
                    .orElseThrow(() -> new ForbiddenException("This course is not available"));
            boolean isOwner = course.getTeacher() != null && course.getTeacher().getId().equals(user.getId());
            if (!user.isAdminOrSuperAdmin() && !isOwner) {
                throw new ForbiddenException("This course is not currently active");
            }
        }
        return mapToResponse(course);
    }

    public Course getCourseEntity(Long id) {
        return courseRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + id));
    }

    public List<CourseResponse> getCoursesByTeacher(String teacherEmail) {
        User teacher = userRepository.findByLoginIdentifier(teacherEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Teacher not found: " + teacherEmail));
        return courseRepository.findByTeacher(teacher).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    @Transactional
    public CourseResponse createCourse(CourseRequest request, String teacherEmail) {
        User teacher = userRepository.findByLoginIdentifier(teacherEmail)
                .orElseThrow(() -> new ResourceNotFoundException("Teacher not found: " + teacherEmail));

        if (teacher.getRole() != Role.TEACHER && !teacher.isAdminOrSuperAdmin()) {
            throw new ForbiddenException("Only teachers can create courses");
        }

        Course course = new Course();
        course.setTitle(request.getTitle());
        course.setDescription(request.getDescription());
        course.setTeacher(teacher);
        course.setActive(true);

        Course saved = courseRepository.save(course);
        notificationService.notifySuperAdmin(
                "New Course Created",
                "Course '" + saved.getTitle() + "' was created by " + teacher.getName() + " (" + teacher.getMobileNumber() + ").",
                "ACADEMIC",
                "/admin/courses.html"
        );
        auditLogService.logAction(teacher.getMobileNumber(), "COURSE_CREATED", "COURSE",
                String.valueOf(saved.getId()), "Created course: " + saved.getTitle(), null);
        return mapToResponse(saved);
    }

    @Transactional
    public CourseResponse updateCourse(Long courseId, CourseRequest request, String userEmail) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + courseId));

        User user = userRepository.findByLoginIdentifier(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userEmail));

        if (!user.isAdminOrSuperAdmin() && !course.getTeacher().getId().equals(user.getId())) {
            throw new ForbiddenException("You are not authorized to update this course");
        }

        course.setTitle(request.getTitle());
        course.setDescription(request.getDescription());

        Course updated = courseRepository.save(course);
        return mapToResponse(updated);
    }

    @Transactional
    public void deleteCourse(Long courseId, String userEmail) {
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new ResourceNotFoundException("Course not found with id: " + courseId));

        User user = userRepository.findByLoginIdentifier(userEmail)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userEmail));

        if (!user.isAdminOrSuperAdmin() && !course.getTeacher().getId().equals(user.getId())) {
            throw new ForbiddenException("You are not authorized to delete this course");
        }

        // Clean deletion of all dependent records to preserve relational integrity
        // 1. Grades
        gradeRepository.deleteAll(gradeRepository.findByCourseId(courseId));

        // 2. Lesson progress & lessons & modules
        List<Module> modules = moduleRepository.findByCourseIdOrderByOrderIndexAsc(courseId);
        for (Module m : modules) {
            List<Lesson> lessons = lessonRepository.findByModuleOrderByOrderIndexAsc(m);
            for (Lesson l : lessons) {
                lessonProgressRepository.deleteAll(lessonProgressRepository.findByLessonId(l.getId()));
                lessonRepository.delete(l);
            }
            moduleRepository.delete(m);
        }

        // 3. Quizzes, questions, options, attempts
        List<Quiz> quizzes = quizRepository.findByCourseId(courseId);
        for (Quiz q : quizzes) {
            quizAttemptRepository.deleteAll(quizAttemptRepository.findByQuizId(q.getId()));

            List<QuizQuestion> questions = quizQuestionRepository.findByQuizId(q.getId());
            for (QuizQuestion qq : questions) {
                quizOptionRepository.deleteAll(quizOptionRepository.findByQuestionId(qq.getId()));
                quizQuestionRepository.delete(qq);
            }
            quizRepository.delete(q);
        }

        // 4. Assignments & submissions (including uploaded files)
        List<Assignment> assignments = assignmentRepository.findByCourseId(courseId);
        for (Assignment a : assignments) {
            List<AssignmentSubmission> subs = assignmentSubmissionRepository.findByAssignmentId(a.getId());
            if (fileStorageService != null) {
                for (AssignmentSubmission s : subs) {
                    if (s.getSubmissionFileName() != null) {
                        fileStorageService.deleteFile("submissions", s.getSubmissionFileName());
                    }
                }
                if (a.getAttachmentFileName() != null) {
                    fileStorageService.deleteFile("assignments", a.getAttachmentFileName());
                }
            }
            assignmentSubmissionRepository.deleteAll(subs);
            assignmentRepository.delete(a);
        }

        // 5. Study materials & bookmarks (including uploaded files)
        if (studyMaterialRepository != null) {
            List<StudyMaterial> materials = studyMaterialRepository.findByCourseId(courseId);
            for (StudyMaterial mat : materials) {
                if (studyMaterialBookmarkRepository != null) {
                    studyMaterialBookmarkRepository.deleteByMaterialId(mat.getId());
                }
                if (fileStorageService != null && mat.getFileName() != null) {
                    fileStorageService.deleteFile("materials", mat.getFileName());
                }
            }
            studyMaterialRepository.deleteAll(materials);
        }

        // 6. Attendance sessions & records (cascade removes records)
        if (attendanceSessionRepository != null) {
            List<AttendanceSession> sessions = attendanceSessionRepository.findByCourseIdOrderBySessionDateDesc(courseId);
            attendanceSessionRepository.deleteAll(sessions);
        }

        // 7. Discussion threads & replies (cascade removes replies)
        if (discussionThreadRepository != null) {
            discussionThreadRepository.deleteAll(discussionThreadRepository.findByCourseIdOrderByPinnedDescCreatedAtDesc(courseId));
        }

        // 8. Course announcements, calendar events, and certificates
        if (announcementRepository != null) {
            List<Announcement> announcements = announcementRepository.findByCourseIdOrderByCreatedAtDesc(courseId);
            announcementRepository.deleteAll(announcements);
        }
        if (academicCalendarRepository != null) {
            List<AcademicCalendarEvent> events = academicCalendarRepository.findByCourseId(courseId);
            academicCalendarRepository.deleteAll(events);
        }
        if (certificateRepository != null) {
            certificateRepository.deleteAll(certificateRepository.findByCourseId(courseId));
        }

        // 9. Enrollments
        enrollmentRepository.deleteAll(enrollmentRepository.findByCourseId(courseId));

        // 10. Delete course
        courseRepository.delete(course);
    }

    public CourseResponse mapToResponse(Course course) {
        CourseResponse response = new CourseResponse();
        response.setId(course.getId());
        response.setTitle(course.getTitle());
        response.setDescription(course.getDescription());
        response.setTeacherId(course.getTeacher().getId());
        response.setTeacherName(course.getTeacher().getName());
        response.setActive(course.isActive());
        response.setCreatedAt(course.getCreatedAt());
        response.setUpdatedAt(course.getUpdatedAt());
        return response;
    }
}
