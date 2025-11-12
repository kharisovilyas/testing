final case class FooId(value: Int) extends AnyVal
final case class Foo(id: FooId, references: List[FooId], data: String)

/**
 * Интерфейс общения с БД
 */
trait FooRepository[F[_]] {
  /**
   * Метод выгрузки данных из БД
   * F[Set[Foo] - отложенное вычисление множества Foo в контексте F
   */
  def read(ids: List[FooId]): F[Set[Foo]]
}