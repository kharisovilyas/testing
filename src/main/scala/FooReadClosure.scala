import cats._
import cats.syntax.all._

object FooReadClosure {
  def readClosure[F[_] : Monad](repo: FooRepository[F], ids: List[FooId]): F[Set[Foo]] = {
    // Сделано для удобства, чтобы не нагружать код
    final case class FetchState(pendingIds: Set[FooId], fetchedFoos: Set[Foo])
    // Использую Monad[F] из Cats - для удобства и чистоты кода
    // Использую Set, чтобы избавиться от дубликатов при обходе графа refs
    Monad[F].tailRecM(FetchState(ids.toSet, Set.empty[Foo])) {
      // Ситуация когда перебрали все ids мы возвращаем аккумулятор, или список был пустой изначально
      case FetchState(pendingIds, fetchedFoos) =>
        if (pendingIds.isEmpty) {
          // Условие завершения, по документации TypeLevel Right закончит рекурсию и вернет аккумулятор, что нам и нужно
          Monad[F].pure(Right(fetchedFoos))
        }
        else {
          // Продолжаем рекурсию, получаем данные из БД с помощью trait'а.
          repo.read(pendingIds.toList)
            .map {
              foos =>
                // Вычисляем какие ids видели (аккумулятор ++ текущая распаковка)
                val allFetchedIds = fetchedFoos.map(_.id) ++ foos.map(_.id)
                // foos.flatMap(_.references) - все ссылки из загруженных объектов
                // -- allFetchedIds минус те что уже видели
                // Предотвратит бесконечную рекурсию, если такая ситуация возникнет
                val nextPendingIds = foos.flatMap(_.references).toSet -- allFetchedIds
                Left(FetchState(nextPendingIds, fetchedFoos ++ foos))
            }
        }
    }
  }
}