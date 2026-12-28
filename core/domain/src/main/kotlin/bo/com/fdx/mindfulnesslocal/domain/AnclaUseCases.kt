package bo.com.fdx.mindfulnesslocal.domain

import bo.com.fdx.mindfulnesslocal.domain.repository.CatalogRepository
import bo.com.fdx.mindfulnesslocal.domain.repository.MeditationRepository
import bo.com.fdx.mindfulnesslocal.domain.repository.TagRepository
import bo.com.fdx.mindfulnesslocal.domain.time.TimeProvider
import bo.com.fdx.mindfulnesslocal.domain.usecase.AddObservationUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.AttachTagUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ComputeHabitAndValueUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ComputePracticeInsightsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.CreateSessionUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.CreateTechniqueUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.DetachTagUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.EnsureDefaultTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.CreateCustomObservationOptionUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.EnsureDefaultObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.FilterSessionHistoryUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.GetSessionUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ListAssessmentsForSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ListObservationsForSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.MoveSessionToTrashUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveActiveSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveCatalogItemsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveObservationCatalogUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveSessionUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveSessionHistoryUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveTagsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveTrashSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.PurgeSessionUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.RemoveObservationUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.RestoreSessionUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.RenameTechniqueUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.SaveAssessmentUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.SaveSessionReflectionUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.SetTechniqueActiveUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.UpdateSessionUseCase

class AnclaUseCases(
    meditationRepository: MeditationRepository,
    catalogRepository: CatalogRepository,
    tagRepository: TagRepository,
    timeProvider: TimeProvider,
) {
    val observeActiveSessions = ObserveActiveSessionsUseCase(meditationRepository)
    val filterSessionHistory = FilterSessionHistoryUseCase()
    val observeSessionHistory = ObserveSessionHistoryUseCase(observeActiveSessions, filterSessionHistory)
    val observeTrashSessions = ObserveTrashSessionsUseCase(meditationRepository)
    val observeSession = ObserveSessionUseCase(meditationRepository)
    val getSession = GetSessionUseCase(meditationRepository)
    val listObservationsForSessions = ListObservationsForSessionsUseCase(meditationRepository)
    val listAssessmentsForSessions = ListAssessmentsForSessionsUseCase(meditationRepository)
    val computePracticeInsights = ComputePracticeInsightsUseCase()
    val computeHabitAndValue = ComputeHabitAndValueUseCase()
    val createSession = CreateSessionUseCase(meditationRepository)
    val updateSession = UpdateSessionUseCase(meditationRepository)
    val moveSessionToTrash = MoveSessionToTrashUseCase(meditationRepository, timeProvider)
    val restoreSession = RestoreSessionUseCase(meditationRepository, timeProvider)
    val purgeSession = PurgeSessionUseCase(meditationRepository)
    val saveAssessment = SaveAssessmentUseCase(meditationRepository)
    val saveSessionReflection = SaveSessionReflectionUseCase(meditationRepository, catalogRepository, timeProvider)
    val addObservation = AddObservationUseCase(meditationRepository)
    val removeObservation = RemoveObservationUseCase(meditationRepository)
    val attachTag = AttachTagUseCase(meditationRepository, timeProvider)
    val detachTag = DetachTagUseCase(meditationRepository)
    val observeCatalogItems = ObserveCatalogItemsUseCase(catalogRepository)
    val observeAllTechniques = ObserveAllTechniquesUseCase(catalogRepository)
    val ensureDefaultTechniques = EnsureDefaultTechniquesUseCase(catalogRepository, timeProvider)
    val ensureDefaultObservationCatalog = EnsureDefaultObservationCatalogUseCase(catalogRepository, timeProvider)
    val observeObservationCatalog = ObserveObservationCatalogUseCase(catalogRepository)
    val createCustomObservationOption = CreateCustomObservationOptionUseCase(catalogRepository, timeProvider)
    val createTechnique = CreateTechniqueUseCase(catalogRepository, timeProvider)
    val renameTechnique = RenameTechniqueUseCase(catalogRepository, timeProvider)
    val setTechniqueActive = SetTechniqueActiveUseCase(catalogRepository, timeProvider)
    val observeTags = ObserveTagsUseCase(tagRepository)
}
