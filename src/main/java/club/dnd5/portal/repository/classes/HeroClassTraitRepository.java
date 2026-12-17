package club.dnd5.portal.repository.classes;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import club.dnd5.portal.model.classes.HeroClassTrait;

import java.util.Collection;
import java.util.List;

@Repository
public interface HeroClassTraitRepository extends JpaRepository<HeroClassTrait, Integer>{
	List<HeroClassTrait> findAllByHeroClassIdAndArchitypeFalse(Integer heroClassId);

	/** Умение класса, в одном из списков которого правятся варианты типа (db/changelog 0072). */
	@Query(value = "SELECT * FROM hero_class_traits WHERE option_lists @> jsonb_build_array(jsonb_build_object('type', CAST(:type AS text))) ORDER BY id LIMIT 1", nativeQuery = true)
	java.util.Optional<HeroClassTrait> findFirstByOptionListType(@Param("type") String type);

	@Modifying
	@Query("DELETE FROM HeroClassTrait t WHERE t.heroClass.id = :heroClassId AND t.architype = false AND t.id NOT IN :ids")
	void deleteClassTraitsNotIn(@Param("heroClassId") Integer heroClassId, @Param("ids") Collection<Integer> ids);

	@Modifying
	@Query("DELETE FROM HeroClassTrait t WHERE t.heroClass.id = :heroClassId AND t.architype = false")
	void deleteClassTraits(@Param("heroClassId") Integer heroClassId);

}
