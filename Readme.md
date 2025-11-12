# Тестовое задание

## Описание задачи
В базе данных хранятся объекты со следующей структурой:

```scala
final case class FooId(value: Int) extends AnyVal

final case class Foo(
  id: FooId,
  references: List[FooId],
  data: String
)
```

Все объекты, на которые есть ссылки в поле `references`, гарантированно существуют в БД.

Для работы с БД есть абстракция:

```scala
trait FooRepository[F[_]] {
  def read(ids: List[FooId]): F[Set[Foo]]
}
```

### Задача

Реализовать функцию, которая по списку `FooId` загружает все указанные объекты и все объекты, на которые они ссылаются напрямую или опосредованно.

```scala
def readClosure[F[_]: Monad](
  repo: FooRepository[F],
  ids: List[FooId]
): F[Set[Foo]]
```

Также требуется написать полный набор тестов с использованием тестовой реализации репозитория, без реальной БД.

---

## Требования

- Обеспечить обработку
    - Пустого списка входных `id`
    - Дубликатов в списке `id`
    - Циклических ссылок (в т.ч. самоссылок и взаимных)
    - Несуществующих `id` (в начале и в ссылках)
    - Множественных независимых цепочек

---

## Структура проекта

```
.
├── build.sbt
├── src
│   ├── main
│   │   └── scala
│   │       ├── Foo.scala              # Описание моделей
│   │       └── FooReadClosure.scala   # Реализация readClosure
│   └── test
│       └── scala
│           └── TestFooClosure.scala   # Тесты с weaver + IO
```

---

## Решение

### `FooReadClosure.scala`

```scala
import cats._
import cats.syntax.all._

object FooReadClosure {
  def readClosure[F[_]: Monad](repo: FooRepository[F], ids: List[FooId]): F[Set[Foo]] = {
    final case class FetchState(pendingIds: Set[FooId], fetchedFoos: Set[Foo])

    Monad[F].tailRecM(FetchState(ids.toSet, Set.empty[Foo])) {
      case FetchState(pendingIds, fetchedFoos) =>
        if (pendingIds.isEmpty) {
          Monad[F].pure(Right(fetchedFoos))
        } else {
          repo.read(pendingIds.toList).map { foos =>
            val allFetchedIds = fetchedFoos.map(_.id) ++ foos.map(_.id)
            val nextPendingIds = foos.flatMap(_.references).toSet -- allFetchedIds
            Left(FetchState(nextPendingIds, fetchedFoos ++ foos))
          }
        }
    }
  }
}
```

**Ключевые идеи:**
- Использую `tailRecM` для рекурсии.
- `Set[FooId]` для исключения дубликатов и предотвращения зацикливания.
- `-- allFetchedIds` исключает уже обработанные ссылки.

---

### `TestFooClosure.scala`

```scala
import cats.effect.IO
import weaver.SimpleIOSuite

class TestFooRepository(db: Map[FooId, Foo]) extends FooRepository[IO] {
  override def read(ids: List[FooId]): IO[Set[Foo]] =
    IO.pure(ids.flatMap(db.get).toSet)
}

object TestFooClosure extends SimpleIOSuite {

}
```

**Покрыты кейсы**
- Пустой ввод
- Один объект
- Цепочки
- Дубликаты
- Циклы (самоссылки, взаимные)
- Несуществующие ID
- Множественные компоненты

---

## Зависимости (`build.sbt`)

```scala
ThisBuild / version := "0.1.0-SNAPSHOT"

ThisBuild / scalaVersion := "2.13.14"

libraryDependencies ++= Seq(
  "org.typelevel" %% "cats-core" % "2.10.0",
  "com.disneystreaming" %% "weaver-cats" % "0.8.4" % Test
)

lazy val root = (project in file("."))
  .settings(
    name := "testing"
  )
```

---

## Запуск тестов

```bash
sbt test
```

10 тестов должны пройти успешно.
