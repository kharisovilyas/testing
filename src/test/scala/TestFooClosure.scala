import cats.effect.IO
import weaver.SimpleIOSuite

// Наследуется от FooRepository[IO]
class TestFooRepository(db: Map[FooId, Foo]) extends FooRepository[IO] {
  override def read(ids: List[FooId]): IO[Set[Foo]] =
    IO.pure(
      ids
        .flatMap(db.get) // преобразование List[FooId] в List[Foo]
        .toSet // убираем дубликаты, если есть
    )
  // : IO[Set[Foo]]
}

// Использую Weaver
object TestFooClosure extends SimpleIOSuite {

  // Создаем граф объектов
  // 1 -> 2 -> 3
  val foo1 = Foo(FooId(1), references = List(FooId(2)), data = "one string in foo1")
  val foo2 = Foo(FooId(2), references = List(FooId(3)), data = "one string in foo2")
  val foo3 = Foo(FooId(3), references = Nil, data = "one string in foo3") // Foo3 в конце цепочки

  // 4 -> 4 -> 4 -> ...
  val foo4 = Foo(FooId(4), references = List(FooId(4)), data = "one string in foo4. testing cyclic")

  // 5 -> 6 -> 5 -> ...
  val foo5 = Foo(FooId(5), references = List(FooId(6)), data = "one string in foo5")
  val foo6 = Foo(FooId(6), references = List(FooId(5)), data = "one string in foo6. testing cyclic") // Взаимная циклическая ссылка

  // БД это Map
  val testDb: Map[FooId, Foo] = List(foo1, foo2, foo3, foo4, foo5, foo6).map(f => f.id -> f).toMap
  val repo = new TestFooRepository(testDb)

  //-------------------------------------------БАЗОВЫЕ СЛУЧАИ-------------------------------------------
  test("Тест пустого Set для пустого списка id") {
    for {
      result <- FooReadClosure.readClosure[IO](repo, List.empty[FooId])
    } yield expect.same(result, Set.empty[Foo])
  }

  test("Тест загружен один объект без ссылок") {
    for {
      result <- FooReadClosure.readClosure[IO](repo, List(FooId(3)))
    } yield expect.same(result, Set(foo3))
  }

  //-------------------------------------РЕКУРСИВНЫЙ ОБХОД-----------------------------------------------
  test("Тест загрузка объекта и его прямой ссылки") {
    for {
      result <- FooReadClosure.readClosure[IO](repo, List(FooId(2)))
    } yield expect.same(result, Set(foo2, foo3)) // foo2 ссылается на foo3
  }

  test("Тест транзитивного замыкания") {
    for {
      result <- FooReadClosure.readClosure[IO](repo, List(FooId(1)))
    } yield expect.same(result, Set(foo1, foo2, foo3)) // Цепочка 1 -> 2 -> 3
  }

  //-------------------------------------ДУБЛИКАТЫ------------------------------------------------------
  test("Тест дубликаты в начальном списке id") {
    for {
      result <- FooReadClosure.readClosure[IO](repo, List(FooId(1), FooId(1)))
    } yield expect.same(result, Set(foo1, foo2, foo3)) // Результат должен быть таким же как без дубликатов
  }

  test("Тест загрузка нескольких независимых цепочек") {
    for {
      result <- FooReadClosure.readClosure[IO](repo, List(FooId(1), FooId(5)))
    } yield expect.same(result, Set(foo1, foo2, foo3, foo5, foo6)) // Обе цепочки + циклическая пара
  }

  //-------------------------------------ЦИКЛИЧЕСКИЕ ССЫЛКИ---------------------------------------------
  test("Тест корректной обработки циклической ссылки на себя") {
    for {
      result <- FooReadClosure.readClosure[IO](repo, List(FooId(4)))
    } yield expect.same(result, Set(foo4)) // Только сам объект, без бесконечной рекурсии
  }

  test("Тест корректной обработки взаимных циклических ссылок") {
    for {
      result <- FooReadClosure.readClosure[IO](repo, List(FooId(5)))
    } yield expect.same(result, Set(foo5, foo6)) // Оба объекта цикла, но без повторного обхода
  }

  //----------------------------------ОТСУТСТВУЮЩИЕ ДАННЫХ---------------------------------------------
  test("Тест игнорирование несуществующих id в начальном списке") {
    for {
      result <- FooReadClosure.readClosure[IO](repo, List(FooId(999)))
    } yield expect.same(result, Set.empty[Foo]) // Пустой результат для несуществующего ID
  }

  test("Тест игнорирование несуществующих ссылок в процессе обхода") {
    val fooWithMissingRef = Foo(FooId(10), references = List(FooId(99999)), data = "this is test-case")
    // Новый репо с объектом fooWithMissingRef
    val repoWithMissingRef = new TestFooRepository(testDb + (fooWithMissingRef.id -> fooWithMissingRef))

    for {
      result <- FooReadClosure.readClosure[IO](repoWithMissingRef, List(FooId(10)))
    } yield expect.same(result, Set(fooWithMissingRef)) // Только исходный объект, ссылка игнорируется
  }
}